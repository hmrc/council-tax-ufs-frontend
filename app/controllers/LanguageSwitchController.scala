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

package controllers

import com.google.inject.Inject
import config.FrontendAppConfig
import controllers.actions.SessionIdentifierAction
import models.audit.{LanguageToggleAuditEvent, PropertySearchAuditEvent}
import pages.{AdvancedPropertySearchPage, PostcodeSearchPage, SelectedPropertyPage}
import play.api.Logging
import play.api.http.HeaderNames.REFERER
import play.api.i18n.Lang
import play.api.mvc._
import repositories.SessionRepository
import services.AuditService
import uk.gov.hmrc.http.SessionKeys
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import uk.gov.hmrc.play.language.{LanguageController, LanguageUtils}

import java.net.URI
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Try
import scala.util.control.NonFatal

class LanguageSwitchController @Inject()(
                                          appConfig: FrontendAppConfig,
                                          languageUtils: LanguageUtils,
                                          cc: ControllerComponents,
                                          sessionIdentify: SessionIdentifierAction,
                                          sessionRepository: SessionRepository,
                                          auditService: AuditService
                                        )(implicit ec: ExecutionContext) extends LanguageController(languageUtils, cc) with Logging {

  override def fallbackURL: String = routes.IndexController.onPageLoad().url
  override def languageMap: Map[String, Lang] = appConfig.languageMap

  // audits the toggle, then switches exactly as before; auditing never delays or blocks the switch
  override def switchToLanguage(language: String): Action[AnyContent] = Action.async { implicit request =>
    auditToggle(language)
    super.switchToLanguage(language)(request)
  }

  private def auditToggle(language: String)(implicit request: Request[AnyContent]): Unit = {
    implicit val hc = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

    (for {
      userId  <- sessionIdentify.resolveUserId(request)
      answers <- answersFor(userId)
    } yield LanguageToggleAuditEvent(
      userId           = userId.map(PropertySearchAuditEvent.auditUserId),
      pageUrl          = pageUrl(request),
      languageSelected = languageMap.get(language).map(_.code).getOrElse(language),
      searchedPostcode = answers.flatMap(searchedPostcode),
      property         = answers.flatMap(_.get(SelectedPropertyPage))
    )).map(auditService.auditLanguageToggle)
      .recover { case NonFatal(ex) => logger.warn(s"[LanguageSwitchController] LanguageToggle not audited: ${ex.getClass.getSimpleName}") }
  }

  /**
   * Every toggle has to report the same metrics, so the answers are read from both records that can
   * hold them: the signed-in user's (internalId) and the one from before sign-in (mdtp sessionId).
   * A toggle can land either side of the migration that moves one onto the other, and a failed auth
   * retrieval falls back to the sessionId, so looking in only one place loses the property details on
   * some toggles. Values from the resolved user's record win where both have an answer.
   */
  private def answersFor(userId: Option[String])(implicit request: RequestHeader): Future[Option[models.UserAnswers]] = {
    val ids = (userId.toSeq ++ request.session.get(SessionKeys.sessionId)).distinct
    Future
      .traverse(ids)(sessionRepository.get)
      .map(_.flatten.reduceLeftOption((preferred, fallback) => preferred.copy(data = fallback.data deepMerge preferred.data)))
  }

  // only one search is kept at a time: each search page clears the other's answer
  private def searchedPostcode(answers: models.UserAnswers): Option[String] =
    answers.get(PostcodeSearchPage)
      .orElse(answers.get(AdvancedPropertySearchPage).map(_.postcode))
      .map(_.trim.toUpperCase(java.util.Locale.ROOT))
      .filter(_.nonEmpty)

  // the page the user was on: path of the Referer only, so no query-string values are recorded
  private def pageUrl(request: RequestHeader): String =
    request.headers.get(REFERER).flatMap(r => Try(new URI(r).getPath).toOption).filter(_.nonEmpty).getOrElse("unknown")
}