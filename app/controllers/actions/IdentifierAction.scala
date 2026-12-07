/*
 * Copyright 2026 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package controllers.actions

import com.google.inject.Inject
import config.FrontendAppConfig
import controllers.routes
import models.audit.UserLoginAuditEvent
import models.requests.IdentifierRequest
import play.api.Logging
import play.api.mvc.Results._
import play.api.mvc._
import services.{AuditService, UserAnswersMigrationService}
import uk.gov.hmrc.auth.core._
import uk.gov.hmrc.auth.core.retrieve.v2.Retrievals
import uk.gov.hmrc.http.{HeaderCarrier, SessionKeys, UnauthorizedException}
import uk.gov.hmrc.play.http.HeaderCarrierConverter

import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

trait IdentifierAction extends ActionBuilder[IdentifierRequest, AnyContent] with ActionFunction[Request, IdentifierRequest]

/**
 * Once pre-login answers have been migrated, `k` has done its job: redirect to the same GET URL
 * without it, so it never stays in the address bar, history, bookmarks or Referer headers.
 */
private[actions] object PreLoginParam {
  import UserAnswersMigrationService.PreLoginSessionParam

  def removeFromUrl(request: RequestHeader): Option[Result] =
    if (request.method == "GET" && request.queryString.contains(PreLoginSessionParam)) {
      Some(Redirect(request.path, request.queryString - PreLoginSessionParam))
    } else {
      None
    }
}

/**
 * All user answers live in one record per user:
 *  - signed in      -> keyed by internalId
 *  - not signed in  -> keyed by the mdtp sessionId
 * On sign-in, answers saved under the pre-login sessionId are merged into the internalId record
 * (see UserAnswersMigrationService).
 */
class AuthenticatedIdentifierAction @Inject()(
                                               override val authConnector: AuthConnector,
                                               config: FrontendAppConfig,
                                               migrationService: UserAnswersMigrationService,
                                               auditService: AuditService,
                                               val parser: BodyParsers.Default
                                             )
                                             (implicit val executionContext: ExecutionContext) extends IdentifierAction with AuthorisedFunctions with Logging {

  override def invokeBlock[A](request: Request[A], block: IdentifierRequest[A] => Future[Result]): Future[Result] = {

    implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

    authorised().retrieve(Retrievals.internalId) {
      _.map {
        internalId =>
          migrationService.migrate(migrationService.preLoginSessionIds(request), internalId).map(_ => internalId)
      }.getOrElse(throw new UnauthorizedException("Unable to retrieve internal Id"))
    } flatMap {
      internalId =>
        val result = PreLoginParam.removeFromUrl(request).fold(block(IdentifierRequest(request, internalId)))(Future.successful)
        LoginAudit.auditOncePerLogin(request, result) {
          loginProvider.foreach { provider =>
            auditService.auditUserLogin(UserLoginAuditEvent(internalId, UserLoginAuditEvent.loginMethod(provider)))
          }
        }
    } recover {
      case _: NoActiveSession =>
        Redirect(config.loginUrl, Map("continue" -> Seq(config.signInContinueUrl(request.uri, hc.sessionId.map(id => migrationService.encryptSessionId(id.value))))))
      case _: AuthorisationException =>
        Redirect(routes.UnauthorisedController.onPageLoad())
    }
  }

  /**
   * How the user signed in, asked for separately so it only costs a call when a sign-in is audited.
   *
   * identityProviderType ("SCP" or "ONE_LOGIN") is the more precise answer but is an allowlisted
   * retrieval: auth answers 403 to services that are not on the list. credentials.providerType
   * ("GovernmentGateway" or "one-login") is open to every service, so it is used whenever the first
   * is unavailable, which keeps loginMethod populated without waiting on an allowlist change.
   */
  private def loginProvider(implicit hc: HeaderCarrier): Future[Option[String]] =
    authorised().retrieve(Retrievals.identityProviderType)(Future.successful)
      .recover {
        case NonFatal(e) =>
          logger.info(s"identityProviderType unavailable, falling back to credentials.providerType for UserLogin. If this is a 403, the service is not on auth's identityProviderType allowlist: ${e.getMessage}")
          None
      }
      .flatMap {
        case provider @ Some(_) => Future.successful(provider)
        case None               => credentialsProviderType
      }

  private def credentialsProviderType(implicit hc: HeaderCarrier): Future[Option[String]] =
    authorised().retrieve(Retrievals.credentials)(Future.successful)
      .map(_.map(_.providerType))
      .recover {
        case NonFatal(e) =>
          logger.warn(s"Could not retrieve credentials, UserLogin will record loginMethod Unknown: ${e.getMessage}")
          None
      }
}

/**
 * A sign-in always starts a new mdtp session, so the session id says whether this sign-in has already
 * been audited: once it has, the id is kept in the session and the UserLogin event is not sent again.
 */
private[actions] object LoginAudit {
  val SessionKey = "ufs.loginAudited"

  def auditOncePerLogin(request: RequestHeader, result: Future[Result])(audit: => Unit)
                       (implicit hc: HeaderCarrier, ec: ExecutionContext): Future[Result] =
    hc.sessionId.map(_.value) match {
      case Some(sessionId) if !request.session.get(SessionKey).contains(sessionId) =>
        audit
        result.map(_.addingToSession(SessionKey -> sessionId)(request))
      case _ =>
        result
    }
}

/**
 * For pages that do not require sign-in. Uses internalId when the user is already signed in
 * (so public and authenticated pages share the same answers), otherwise the mdtp sessionId.
 */
class SessionIdentifierAction @Inject()(
                                         override val authConnector: AuthConnector,
                                         migrationService: UserAnswersMigrationService,
                                         val parser: BodyParsers.Default
                                       )
                                       (implicit val executionContext: ExecutionContext) extends IdentifierAction with AuthorisedFunctions {

  override def invokeBlock[A](request: Request[A], block: IdentifierRequest[A] => Future[Result]): Future[Result] =
    resolveUserId(request).flatMap {
      case Some(id) => PreLoginParam.removeFromUrl(request).fold(block(IdentifierRequest(request, id)))(Future.successful)
      case None     => Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
    }

  /** internalId when signed in, otherwise the mdtp sessionId; None when there is no session at all. */
  def resolveUserId(request: RequestHeader): Future[Option[String]] = {

    implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

    val sessionId = hc.sessionId.map(_.value)

    if (request.session.get(SessionKeys.authToken).isEmpty) {
      Future.successful(sessionId)
    } else {
      authorised().retrieve(Retrievals.internalId) {
        case Some(internalId) =>
          migrationService.migrate(migrationService.preLoginSessionIds(request), internalId).map(_ => Some(internalId))
        case None =>
          Future.successful(sessionId)
      } recover {
        case _: AuthorisationException => sessionId
      }
    }
  }
}