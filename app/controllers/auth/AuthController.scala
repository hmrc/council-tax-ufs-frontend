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

package controllers.auth

import config.FrontendAppConfig
import controllers.actions.SessionIdentifierAction
import models.FeedbackOrigin
import models.audit.{FeedbackAuditEvent, PropertySearchAuditEvent}
import models.requests.IdentifierRequest
import play.api.i18n.I18nSupport
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import services.AuditService
import uk.gov.hmrc.http.SessionKeys
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.play.http.HeaderCarrierConverter

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class AuthController @Inject()(
                                val controllerComponents: MessagesControllerComponents,
                                config: FrontendAppConfig,
                                sessionRepository: SessionRepository,
                                identify: SessionIdentifierAction,
                                auditService: AuditService
                              )(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport {

  // signs out and continues to the feedback service. `origin` is the origin tag of where the user came from
  // (e.g. CTUFS-challenge after a request is sent); anything unknown, or none, is the plain logout feedback
  def signOut(origin: Option[String]): Action[AnyContent] = identify.async {
    implicit request =>
      val feedbackOrigin = origin.flatMap(FeedbackOrigin.fromTag).getOrElse(FeedbackOrigin.Logout)
      val feedbackUrl    = config.feedbackUrl(feedbackOrigin)
      auditService.auditFeedback(FeedbackAuditEvent(
        Some(PropertySearchAuditEvent.auditUserId(request.userId)), feedbackOrigin.tag, feedbackUrl
      ))(HeaderCarrierConverter.fromRequestAndSession(request, request.session))
      clearAnswers.map {
        _ =>
          Redirect(config.signOutUrl, Map("continue" -> Seq(feedbackUrl)))
      }
  }

  def signOutNoSurvey(): Action[AnyContent] = identify.async {
    implicit request =>
      clearAnswers.map {
        _ =>
          Redirect(config.signOutUrl, Map("continue" -> Seq(routes.SignedOutController.onPageLoad().url)))
      }
  }

  // Clears the signed-in (internalId) record and any leftover sessionId record.
  private def clearAnswers(implicit request: IdentifierRequest[_]): Future[Unit] =
    Future.sequence(
      (request.userId +: request.session.get(SessionKeys.sessionId).toSeq).distinct.map(sessionRepository.clear)
    ).map(_ => ())
}