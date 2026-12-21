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

import controllers.actions.{DataRetrievalAction, IdentifierAction}
import pages.{PropertyAddressPage, SubmissionReferencePage}
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import uk.gov.hmrc.http.SessionKeys
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import views.html.RequestSentView

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class RequestSentController @Inject()(
  override val messagesApi: MessagesApi,
  identify: IdentifierAction,
  getData: DataRetrievalAction,
  val controllerComponents: MessagesControllerComponents,
  view: RequestSentView,
  sessionRepository: SessionRepository
)(implicit ec: ExecutionContext) extends FrontendBaseController with I18nSupport {

  // the answers are wiped once the confirmation is shown, so what the page needs is kept in the
  // session cookie as well: a refresh then shows the same confirmation instead of an error
  private val ReferenceKey = "requestSent.reference"
  private val OriginKey    = "requestSent.origin"
  private val AddressKey   = "requestSent.address"

  def onPageLoad(): Action[AnyContent] = (identify andThen getData).async { implicit request =>
    request.userAnswers match {
      case Some(answers) =>
        answers.get(SubmissionReferencePage) match {
          case Some(reference) =>
            val origin = models.FeedbackOrigin.forJourney(models.Journey.from(answers))
            val address = answers.get(PropertyAddressPage)
            // the request is done: wipe the answers so starting again begins with a clean journey
            Future
              .sequence((request.userId +: request.session.get(SessionKeys.sessionId).toSeq).distinct.map(sessionRepository.clear))
              .map { _ =>
                val remembered = Seq(ReferenceKey -> reference, OriginKey -> origin.tag) ++ address.map(AddressKey -> _)
                Ok(view(reference, origin, address)).removingFromSession(AddressKey).addingToSession(remembered: _*)
              }
          case None =>
            Future.successful(Redirect(routes.CheckYourAnswersController.onPageLoad(models.Journey.from(answers))))
        }
      case None =>
        // answers already wiped: this is a refresh of a confirmation that has been shown
        val remembered = for {
          reference <- request.session.get(ReferenceKey)
          origin    <- request.session.get(OriginKey).flatMap(models.FeedbackOrigin.fromTag)
        } yield Ok(view(reference, origin, request.session.get(AddressKey)))
        Future.successful(remembered.getOrElse(Redirect(routes.JourneyRecoveryController.onPageLoad())))
    }
  }
}
