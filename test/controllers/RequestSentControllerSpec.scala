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

import base.SpecBase
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{atLeastOnce, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.{PropertyAddressPage, SubmissionReferencePage}
import play.api.inject.bind
import repositories.SessionRepository
import controllers.actions.{DataRequiredAction, DataRequiredActionImpl, DataRetrievalAction, FakeIdentifierAction, IdentifierAction}
import play.api.inject.guice.GuiceApplicationBuilder
import models.requests.{IdentifierRequest, OptionalDataRequest}
import play.api.test.FakeRequest
import play.api.test.Helpers._

import scala.concurrent.{ExecutionContext, Future}

class RequestSentControllerSpec extends SpecBase with MockitoSugar {

  "RequestSent Controller" - {

    "must show the reference number and what happens next" in {
      val answers = emptyUserAnswers
        .set(SubmissionReferencePage, "HDJ2123FK7BN").success.value
        .set(PropertyAddressPage, "21, Somerby Court, Bramcote, Nottingham, NG9 3NB").success.value
      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.clear(any())).thenReturn(Future.successful(true))
      val application = applicationBuilder(userAnswers = Some(answers))
        .overrides(bind[SessionRepository].toInstance(mockSessionRepository))
        .build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.RequestSentController.onPageLoad().url)).value
        val html = contentAsString(result)
        verify(mockSessionRepository, atLeastOnce()).clear(any())

        status(result) mustEqual OK
        html must include("Your request has been sent")
        html must include("HDJ2-123F-K7BN")
        html must include("What happens next")
        html must include("govuk-panel--confirmation")
        html must include("21, Somerby Court, Bramcote, Nottingham, NG9 3NB")
        html.indexOf("property-address") must be < html.indexOf("govuk-panel--confirmation")
      }
    }

    "must show the same confirmation again when the browser refreshes the page with the cookie it was given" in {
      val answers = emptyUserAnswers
        .set(SubmissionReferencePage, "HDJ2123FK7BN").success.value
        .set(PropertyAddressPage, "21, Somerby Court, Bramcote, Nottingham, NG9 3NB").success.value
      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.clear(any())).thenReturn(Future.successful(true))
      // the first load wipes the answers, so later loads find none
      @volatile var stored: Option[models.UserAnswers] = Some(answers)
      val wipingDataRetrieval = new DataRetrievalAction {
        override protected implicit val executionContext: ExecutionContext = ExecutionContext.Implicits.global
        override protected def transform[A](request: IdentifierRequest[A]): Future[OptionalDataRequest[A]] = {
          val current = stored
          stored = None
          Future.successful(OptionalDataRequest(request.request, request.userId, current))
        }
      }
      val application = new GuiceApplicationBuilder()
        .overrides(
          bind[DataRequiredAction].to[DataRequiredActionImpl],
          bind[IdentifierAction].to[FakeIdentifierAction],
          bind[DataRetrievalAction].toInstance(wipingDataRetrieval),
          bind[SessionRepository].toInstance(mockSessionRepository)
        )
        .build()

      running(application) {
        val url = routes.RequestSentController.onPageLoad().url
        val firstLoad = route(application, FakeRequest(GET, url)).value
        status(firstLoad) mustEqual OK

        val refresh = route(application, FakeRequest(GET, url).withHeaders(COOKIE -> cookies(firstLoad).map(c => s"${c.name}=${c.value}").mkString("; "))).value
        val html = contentAsString(refresh)

        status(refresh) mustEqual OK
        html must include("Your request has been sent")
        html must include("HDJ2-123F-K7BN")
        html must include("21, Somerby Court, Bramcote, Nottingham, NG9 3NB")
      }
    }

    "must show the same confirmation again when the page is refreshed after the answers have been wiped" in {
      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, routes.RequestSentController.onPageLoad().url).withSession(
          "requestSent.reference" -> "HDJ2123FK7BN",
          "requestSent.origin"    -> models.FeedbackOrigin.Challenge.tag,
          "requestSent.address"   -> "21, Somerby Court, Bramcote, Nottingham, NG9 3NB"
        )
        val result = route(application, request).value
        val html = contentAsString(result)

        status(result) mustEqual OK
        html must include("Your request has been sent")
        html must include("HDJ2-123F-K7BN")
        html must include("21, Somerby Court, Bramcote, Nottingham, NG9 3NB")
      }
    }

    "must send the user back to Check Your Answers if nothing has been submitted" in {
      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.RequestSentController.onPageLoad().url)).value
        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.CheckYourAnswersController.onPageLoad(models.Journey.Challenge).url
      }
    }

    "must redirect to Journey Recovery if there is no session data" in {
      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.RequestSentController.onPageLoad().url)).value
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }
  }
}
