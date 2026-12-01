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

import controllers.actions._
import forms.RequestCouncilTaxBandReviewFormProvider
import javax.inject.Inject
import models.{Mode, NormalMode}
import models.audit.{ChallengeStartedAuditEvent, PropertySearchAuditEvent}
import navigation.Navigator
import pages.{RequestCouncilTaxBandReviewPage, SelectedPropertyPage}
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import services.AuditService
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import views.html.RequestCouncilTaxBandReviewView

import scala.concurrent.{ExecutionContext, Future}

class RequestCouncilTaxBandReviewController @Inject()(
                                        override val messagesApi: MessagesApi,
                                        sessionRepository: SessionRepository,
                                        navigator: Navigator,
                                        sessionIdentify:          SessionIdentifierAction,
                                        getData: DataRetrievalAction,
                                        formProvider: RequestCouncilTaxBandReviewFormProvider,
                                        val controllerComponents: MessagesControllerComponents,
                                        view: RequestCouncilTaxBandReviewView,
                                        auditService: AuditService
                                      )(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport {

  val form = formProvider()

  def onPageLoad(mode: Mode): Action[AnyContent] = (sessionIdentify andThen getData) {
    implicit request =>

      val preparedForm = request.userAnswers.flatMap(_.get(RequestCouncilTaxBandReviewPage)) match {  
        case None => form
        case Some(value) => form.fill(value)
      }

      Ok(view(preparedForm, mode, navigator.backLink(RequestCouncilTaxBandReviewPage, mode, request.userAnswers).url))
  }

  def onSubmit(mode: Mode): Action[AnyContent] = (sessionIdentify andThen getData).async {
    implicit request =>

      form.bindFromRequest().fold(
        formWithErrors =>
          Future.successful(BadRequest(view(formWithErrors, mode, navigator.backLink(RequestCouncilTaxBandReviewPage, mode, request.userAnswers).url))),

        value =>
          for {
            answers <- Future.successful(
              request.userAnswers.getOrElse(
                models.UserAnswers(request.userId)
              )
            )
            updatedAnswers <- Future.fromTry(answers.set(RequestCouncilTaxBandReviewPage, value))
            _ <- sessionRepository.set(updatedAnswers)
          } yield {
            // a challenge starts on Continue here; changing the answer from Check your answers is not a new one
            if (mode == NormalMode)
              auditService.auditChallengeStarted(ChallengeStartedAuditEvent(PropertySearchAuditEvent.auditUserId(request.userId), updatedAnswers.get(SelectedPropertyPage)))
            Redirect(navigator.nextPage(RequestCouncilTaxBandReviewPage, mode, updatedAnswers))
          }
      )
  }
}