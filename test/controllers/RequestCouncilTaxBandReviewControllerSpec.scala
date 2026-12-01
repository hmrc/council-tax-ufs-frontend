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
import forms.RequestCouncilTaxBandReviewFormProvider
import models.{NormalMode, RequestCouncilTaxBandReview, UserAnswers}
import navigation.{FakeNavigator, Navigator}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import org.scalatestplus.mockito.MockitoSugar
import pages.{RequestCouncilTaxBandReviewPage, SelectedPropertyPage}
import play.api.inject.bind
import play.api.mvc.Call
import play.api.test.FakeRequest
import play.api.test.Helpers._
import repositories.SessionRepository
import views.html.RequestCouncilTaxBandReviewView

import scala.concurrent.Future

class RequestCouncilTaxBandReviewControllerSpec extends SpecBase with MockitoSugar {

  def onwardRoute = Call("GET", "/foo")

  lazy val requestCouncilTaxBandReviewRoute = routes.RequestCouncilTaxBandReviewController.onPageLoad(NormalMode).url

  val formProvider = new RequestCouncilTaxBandReviewFormProvider()
  val form = formProvider()

  "RequestCouncilTaxBandReview Controller" - {

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, requestCouncilTaxBandReviewRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[RequestCouncilTaxBandReviewView]

        status(result) mustEqual OK

        contentAsString(result) mustEqual view(form, NormalMode, routes.CouncilTaxResponsibleController.onPageLoad(NormalMode).url)(request, messages(application)).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered" in {

      val userAnswers = UserAnswers(userAnswersId).set(RequestCouncilTaxBandReviewPage, RequestCouncilTaxBandReview.values.toSet).success.value

      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, requestCouncilTaxBandReviewRoute)

        val view = application.injector.instanceOf[RequestCouncilTaxBandReviewView]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(form.fill(RequestCouncilTaxBandReview.values.toSet), NormalMode, routes.CouncilTaxResponsibleController.onPageLoad(NormalMode).url)(request, messages(application)).toString
      }
    }

    "must redirect to the next page when valid data is submitted" in {

      val mockSessionRepository = mock[SessionRepository]

      when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(
            bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
            bind[SessionRepository].toInstance(mockSessionRepository)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, requestCouncilTaxBandReviewRoute)
            .withFormUrlEncodedBody(("value[0]", RequestCouncilTaxBandReview.values.head.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must send a ChallengeStarted audit event with the selected property when Continue is pressed" in {
      val property = models.SelectedProperty("13090368000", Some("6 STAYNOR LINK, SELBY, YO8 8GE"), Some("YO8 8GE"), Some("C"),
        Some("England"), Some("Selby"), Some("2800680527300069"), Some("http://www.selby.gov.uk"), Some("None"), Some("No"),
        Some("No"), Some("2020-12-29"), "/council-tax-ufs/property/13090368000")
      val answers  = emptyUserAnswers.set(SelectedPropertyPage, property).success.value

      val mockSessionRepository = mock[SessionRepository]
      val mockAuditService      = mock[services.AuditService]
      when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

      val application =
        applicationBuilder(userAnswers = Some(answers))
          .overrides(
            bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
            bind[SessionRepository].toInstance(mockSessionRepository),
            bind[services.AuditService].toInstance(mockAuditService)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, requestCouncilTaxBandReviewRoute)
            .withSession(uk.gov.hmrc.http.SessionKeys.sessionId -> "session-1")
            .withFormUrlEncodedBody(("value[0]", RequestCouncilTaxBandReview.values.head.toString))

        status(route(application, request).value) mustEqual SEE_OTHER

        val captor = org.mockito.ArgumentCaptor.forClass(classOf[models.audit.ChallengeStartedAuditEvent])
        org.mockito.Mockito.verify(mockAuditService).auditChallengeStarted(captor.capture())(any())
        captor.getValue.property mustBe Some(property)
        // not signed in: the session id is not a user id, so it is sent blank
        captor.getValue.userId mustBe ""
      }
    }

    "must not send a ChallengeStarted audit event when the answer is changed from Check your answers" in {
      val mockSessionRepository = mock[SessionRepository]
      val mockAuditService      = mock[services.AuditService]
      when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(
            bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
            bind[SessionRepository].toInstance(mockSessionRepository),
            bind[services.AuditService].toInstance(mockAuditService)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, routes.RequestCouncilTaxBandReviewController.onSubmit(models.CheckMode).url)
            .withSession(uk.gov.hmrc.http.SessionKeys.sessionId -> "session-1")
            .withFormUrlEncodedBody(("value[0]", RequestCouncilTaxBandReview.values.head.toString))

        status(route(application, request).value) mustEqual SEE_OTHER
        org.mockito.Mockito.verify(mockAuditService, org.mockito.Mockito.never()).auditChallengeStarted(any())(any())
      }
    }

    "must not send a ChallengeStarted audit event when nothing is selected" in {
      val mockAuditService = mock[services.AuditService]
      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers))
        .overrides(bind[services.AuditService].toInstance(mockAuditService))
        .build()

      running(application) {
        val request = FakeRequest(POST, requestCouncilTaxBandReviewRoute)
          .withSession(uk.gov.hmrc.http.SessionKeys.sessionId -> "session-1")
          .withFormUrlEncodedBody(("value", ""))

        status(route(application, request).value) mustEqual BAD_REQUEST
        org.mockito.Mockito.verify(mockAuditService, org.mockito.Mockito.never()).auditChallengeStarted(any())(any())
      }
    }

    "must return a Bad Request and errors when invalid data is submitted" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request =
          FakeRequest(POST, requestCouncilTaxBandReviewRoute)
            .withFormUrlEncodedBody(("value", "invalid value"))

        val boundForm = form.bind(Map("value" -> "invalid value"))

        val view = application.injector.instanceOf[RequestCouncilTaxBandReviewView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(boundForm, NormalMode, routes.CouncilTaxResponsibleController.onPageLoad(NormalMode).url)(request, messages(application)).toString
      }
    }
  }
}