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
import models.{ContactDetails, CouncilTaxResponsible, Journey, ReasonForReview, WhichBand, noticeAlteration, scenarioResponsible}
import pages.{AddressChangedPage, PropertyChangeDatePage, PropertyChangeDetailsPage, CouncilTaxLiabilityStartDatePage, CouncilTaxResponsiblePage, HasEvidencePage, PropertyAddressPage, UninhabitableDatePage, UninhabitableDetailsPlanPage, WhyBandIsWrongPage}
import java.time.LocalDate
import play.api.test.FakeRequest
import play.api.test.Helpers._
import viewmodels.govuk.SummaryListFluency
import views.html.CheckYourAnswersView
import org.jsoup.Jsoup

class CheckYourAnswersControllerSpec extends SpecBase with SummaryListFluency {

  private def challengeAnswers = emptyUserAnswers
    .set(pages.ReasonForReviewPage, ReasonForReview.Bandiswrong).success.value
    .set(pages.WhichBandPage, WhichBand.Bandc).success.value

  /** Posts 'Confirm and send' with the submission stubbed to `outcome`, and returns the audit event it sent. */
  private def auditedSubmission(
                                 answers: models.UserAnswers,
                                 outcome: Either[models.submission.SubmissionFailure, String],
                                 language: String = "en"
                               ): models.audit.FormSubmissionAuditEvent = {
    import org.mockito.ArgumentMatchers.any
    import org.mockito.{ArgumentCaptor, Mockito}

    val submission = org.scalatestplus.mockito.MockitoSugar.mock[services.SubmissionService]
    val audit      = org.scalatestplus.mockito.MockitoSugar.mock[services.AuditService]
    Mockito.when(submission.submit(any(), any())(any())).thenReturn(scala.concurrent.Future.successful(outcome))

    val application = applicationBuilder(userAnswers = Some(answers))
      .overrides(
        play.api.inject.bind[services.SubmissionService].toInstance(submission),
        play.api.inject.bind[services.AuditService].toInstance(audit)
      ).build()

    running(application) {
      val request = FakeRequest(POST, routes.CheckYourAnswersController.onSubmit(Journey.Challenge).url)
        .withCookies(play.api.mvc.Cookie("PLAY_LANG", language))
      status(route(application, request).value) mustEqual SEE_OTHER

      val captor = ArgumentCaptor.forClass(classOf[models.audit.FormSubmissionAuditEvent])
      Mockito.verify(audit).auditFormSubmission(captor.capture())(any())
      captor.getValue
    }
  }

  "Check Your Answers Controller" - {

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url)

        val result = route(application, request).value

        val view = application.injector.instanceOf[CheckYourAnswersView]
        status(result) mustEqual OK
        contentAsString(result) mustEqual view(Seq.empty, routes.ContactDetailsController.onPageLoad(models.NormalMode).url)(request, messages(application)).toString
      }
    }

    "must serve the page at the review-details URL for the journey" in {
      routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url must endWith ("/challenge/review-details")
      routes.CheckYourAnswersController.onPageLoad(Journey.Deletion).url must endWith ("/deletion/review-details")
    }

    "must redirect to the page for the journey the user chose when the URL names the other one" in {
      val challenge = emptyUserAnswers.set(pages.ReasonForReviewPage, ReasonForReview.Bandiswrong).success.value
      val application = applicationBuilder(userAnswers = Some(challenge)).build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Deletion).url)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url
      }
    }

    "must not submit when the URL names the other journey" in {
      val deletion = emptyUserAnswers.set(pages.ReasonForReviewPage, ReasonForReview.Changesaffectedproperty).success.value
      val application = applicationBuilder(userAnswers = Some(deletion)).build()

      running(application) {
        val result = route(application, FakeRequest(POST, routes.CheckYourAnswersController.onSubmit(Journey.Challenge).url)).value

        redirectLocation(result).value mustEqual routes.CheckYourAnswersController.onPageLoad(Journey.Deletion).url
      }
    }

    "must reject an unknown journey in the URL" in {
      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
      running(application) {
        status(route(application, FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url.replace("challenge", "other"))).value) mustEqual BAD_REQUEST
      }
    }

    "must show the saved explanation and a Change link to the editable page" in {
      val answer = "The band does not reflect the evidence for my home."
      val userAnswers = emptyUserAnswers.set(WhyBandIsWrongPage, answer).success.value
      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url)
        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) must include(answer)
        contentAsString(result) must include(routes.WhyBandIsWrongController.onPageLoad(models.CheckMode).url)
      }
    }

    "must list the derelict journey answers in order, with Change links, and no challenge details" in {
      val date = LocalDate.of(2025, 4, 27)
      val userAnswers = derelictAnswers()
        .set(UninhabitableDatePage, date).success.value
        .set(UninhabitableDetailsPlanPage, "Rebuild the roof").success.value
        .set(HasEvidencePage, false).success.value
        .set(WhyBandIsWrongPage, "left over from the band challenge").success.value
      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Deletion).url)
        val html    = contentAsString(route(application, request).value)

        html must include("Rebuild the roof")
        html must include("27 April 2025")
        html must include(routes.UninhabitableDateController.onPageLoad(models.CheckMode).url)
        html must include(routes.UninhabitableDetailsPlanController.onPageLoad(models.CheckMode).url)
        html must include(routes.HasEvidenceController.onPageLoad(models.CheckMode).url)
        html must not include "Challenge details"
        html must not include "left over from the band challenge"
      }
    }

    "must list the split or merged property answers with the wording for the chosen option" in {
      val userAnswers = mergedAnswers
        .set(PropertyChangeDetailsPage, "Two flats knocked through").success.value
        .set(PropertyChangeDatePage, LocalDate.of(2025, 4, 27)).success.value
        .set(AddressChangedPage, "12 New Road").success.value
      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val html = contentAsString(route(application, FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Deletion).url)).value)

        html must include("Two flats knocked through")
        html must include("When the work to merge your properties was completed")
        html must include("27 April 2025")
        html must include("12 New Road")
        html must include(routes.PropertyChangeDetailsController.onPageLoad(models.CheckMode).url)
        html must include(routes.PropertyChangeDateController.onPageLoad(models.CheckMode).url)
        html must include(routes.AddressChangedController.onPageLoad(models.CheckMode).url)
        html must not include "How the property has been split"
      }
    }

    "must group only saved answers under their categories" in {
      val userAnswers = emptyUserAnswers
        .set(PropertyAddressPage, "35 Somerby Court, Nottingham").success.value
        .set(CouncilTaxLiabilityStartDatePage, LocalDate.of(2025, 8, 12)).success.value
        .set(WhyBandIsWrongPage, "My evidence explains why the band is wrong.").success.value
      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url)
        val result = route(application, request).value
        val html = contentAsString(result)

        status(result) mustEqual OK
        html must include("Challenge details")
        html must include("Address")
        html must include("35 Somerby Court, Nottingham")
        html must include("When did you become responsible for paying Council Tax for your home?")
        html must include("Tell us why you think the Council Tax band is wrong?")
        html.indexOf("Address") must be < html.indexOf("Challenge details")
      }
    }

    "must show the Authority to Act notice only when acting for someone" in {
      def page(answers: models.UserAnswers) = {
        val application = applicationBuilder(userAnswers = Some(answers)).build()
        running(application) {
          contentAsString(route(application, FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url)).value)
        }
      }

      page(emptyUserAnswers.set(CouncilTaxResponsiblePage, CouncilTaxResponsible.ActingFor).success.value) must include("Authority to Act")
      page(emptyUserAnswers.set(CouncilTaxResponsiblePage, CouncilTaxResponsible.Yes).success.value) must not include "Authority to Act"
      page(emptyUserAnswers) must include("Print this page")
    }

    "must show the contact details, and the payer details only when acting for someone" in {
      val base = emptyUserAnswers
        .set(pages.ContactDetailsPage, models.ContactDetails("Jo", "Bloggs", Some("jo@example.com"), None, None, None, None, None, None, Set("email"))).success.value
        .set(pages.CouncilTaxPayerDetailsPage, models.CouncilTaxPayerDetails("Pat", "Payer", "pat@example.com")).success.value
      def page(answers: models.UserAnswers) = {
        val application = applicationBuilder(userAnswers = Some(answers)).build()
        running(application) {
          contentAsString(route(application, FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url)).value)
        }
      }

      val direct = page(base)
      direct must include("Jo Bloggs")
      direct must include("jo@example.com")
      direct must include("Contact details")
      direct must include("Preferred contact methods")
      direct must include("Preferred contact")
      direct must include("Email")
      direct must not include "Contact details for the property"
      direct must not include "Pat Payer"

      val acting = page(base.set(CouncilTaxResponsiblePage, CouncilTaxResponsible.ActingFor).success.value)
      acting must include("Pat Payer")
      acting must include("Contact details for the property&#x27;s Council Tax payer")
      acting must include(routes.CouncilTaxPayerDetailsController.onPageLoad(models.CheckMode).url)
    }

    "must show correspondence address fields as separate rows" in {
      val details = ContactDetails(
        "Jo",
        "Bloggs",
        None,
        Some("07324330170"),
        Some("19 Somerby Court"),
        None,
        Some("Nottingham"),
        None,
        Some("NG9 3NB"),
        Set("post")
      )
      val answers = emptyUserAnswers.set(pages.ContactDetailsPage, details).success.value
      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val html = contentAsString(route(application, FakeRequest(
          GET,
          routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url
        )).value)
        val doc = Jsoup.parse(html)

        html must include("Correspondence address")
        html must include("Address line 1")
        html must include("Town or city")
        html must include("Postcode")
        html must include("19 Somerby Court")
        html must include("Nottingham")
        html must include("NG9 3NB")
        doc.select("a[href=" + routes.ContactDetailsController.onPageLoad(models.CheckMode).url + "]").size() mustBe 8
      }
    }

    "must offer a Confirm and send button that posts to the submit route" in {
      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val html = contentAsString(route(application, FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url)).value)
        html must include("Confirm and send")
        html must include(routes.CheckYourAnswersController.onSubmit(Journey.Challenge).url)
        Jsoup.parse(html).select("div[class=govuk-!-display-none-print] form").size() mustBe 1
      }
    }

    "must submit and redirect to the request sent page" in {
      val answers = emptyUserAnswers
        .set(pages.ReasonForReviewPage, ReasonForReview.Bandiswrong).success.value
        .set(pages.scenarioResponsiblePage, scenarioResponsible.Morethan).success.value
        .set(pages.noticeAlterationPage, noticeAlteration.No).success.value
        .set(pages.WhyBandIsWrongPage, "Neighbours are in a lower band").success.value
        .set(pages.WhichBandPage, WhichBand.Bandc).success.value
        .set(pages.ContactDetailsPage, ContactDetails("John", "Smith", Some("john@example.com"), None, None, None, None, None, None, Set("email"))).success.value
        .set(pages.PropertyIdPage, "PROP-1").success.value
      val details = org.scalatestplus.mockito.MockitoSugar.mock[services.PropertyDetailService]
      val bridge  = org.scalatestplus.mockito.MockitoSugar.mock[connectors.BridgeIntegrationConnector]
      org.mockito.Mockito.when(details.getLatestListEntry(org.mockito.ArgumentMatchers.any())(org.mockito.ArgumentMatchers.any()))
        .thenReturn(scala.concurrent.Future.successful(Right(models.LatestListEntry("LATEST", "CVE"))))
      org.mockito.Mockito.when(bridge.submitEnquiry(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())(org.mockito.ArgumentMatchers.any()))
        .thenReturn(scala.concurrent.Future.successful(Right(())))
      val application = applicationBuilder(userAnswers = Some(answers))
        .overrides(
          play.api.inject.bind[services.PropertyDetailService].toInstance(details),
          play.api.inject.bind[connectors.BridgeIntegrationConnector].toInstance(bridge)
        ).build()

      running(application) {
        val result = route(application, FakeRequest(POST, routes.CheckYourAnswersController.onSubmit(Journey.Challenge).url)).value
        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.RequestSentController.onPageLoad().url
      }
    }

    "must submit in the language the user is using when they confirm, not the one they used earlier" in {
      import org.mockito.ArgumentMatchers.{any, eq => eqTo}
      import org.mockito.Mockito.{verify, when}
      import play.api.http.HeaderNames
      import play.api.mvc.Cookie

      val answers = emptyUserAnswers
        .set(pages.ReasonForReviewPage, ReasonForReview.Bandiswrong).success.value
        .set(pages.scenarioResponsiblePage, scenarioResponsible.Morethan).success.value
        .set(pages.noticeAlterationPage, noticeAlteration.No).success.value
        .set(pages.WhyBandIsWrongPage, "Neighbours are in a lower band").success.value
        .set(pages.WhichBandPage, WhichBand.Bandc).success.value

      Seq("cy", "en").foreach { code =>
        val submission = org.scalatestplus.mockito.MockitoSugar.mock[services.SubmissionService]
        when(submission.submit(any(), any())(any())).thenReturn(scala.concurrent.Future.successful(Right("REF")))
        val application = applicationBuilder(userAnswers = Some(answers))
          .overrides(play.api.inject.bind[services.SubmissionService].toInstance(submission)).build()

        running(application) {
          // the language cookie is what the Welsh/English toggle changes, so it holds the language chosen last
          val request = FakeRequest(POST, routes.CheckYourAnswersController.onSubmit(Journey.Challenge).url)
            .withCookies(Cookie("PLAY_LANG", code))
          status(route(application, request).value) mustEqual SEE_OTHER
          verify(submission).submit(any(), eqTo(play.api.i18n.Lang(code)))(any())
        }
      }
    }

    "must send a FormSubmission audit event for a successful submission" in {
      val event = auditedSubmission(challengeAnswers, Right("HDJ2123F"))

      event.challengeId mustEqual "HDJ2123F"
      event.isSuccessful mustEqual true
      event.failureCategory mustBe None
      event.submitted.get("proposedBand") mustEqual Some(WhichBand.Bandc.toString)
    }

    "must send a FormSubmission audit event for a failed submission, with its category and reason" in {
      val failure = models.submission.SubmissionFailure("HDJ2123F", models.submission.SubmissionFailure.Downstream, "down")
      val event   = auditedSubmission(challengeAnswers, Left(failure))

      event.challengeId mustEqual "HDJ2123F"
      event.isSuccessful mustEqual false
      event.failureCategory mustEqual Some("downstream")
      event.failureReason mustEqual Some("down")
    }

    "must record in the audit event the language the user confirmed in" in {
      auditedSubmission(challengeAnswers, Right("HDJ2123F"), language = "cy").language mustEqual "cy"
    }

    "must return to check your answers with an error, keeping the answers, when the submission fails" in {
      val answers = emptyUserAnswers
        .set(pages.ReasonForReviewPage, ReasonForReview.Bandiswrong).success.value
        .set(pages.PropertyIdPage, "PROP-1").success.value
      val details = org.scalatestplus.mockito.MockitoSugar.mock[services.PropertyDetailService]
      org.mockito.Mockito.when(details.getLatestListEntry(org.mockito.ArgumentMatchers.any())(org.mockito.ArgumentMatchers.any()))
        .thenReturn(scala.concurrent.Future.successful(Left("down")))
      val application = applicationBuilder(userAnswers = Some(answers))
        .overrides(play.api.inject.bind[services.PropertyDetailService].toInstance(details)).build()

      running(application) {
        val result = route(application, FakeRequest(POST, routes.CheckYourAnswersController.onSubmit(Journey.Challenge).url)).value
        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url
        flash(result).get("submissionError") mustEqual Some("true")
      }
    }

    "must go to Journey Recovery and not submit when the answers do not make up a journey" in {
      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val result = route(application, FakeRequest(POST, routes.CheckYourAnswersController.onSubmit(Journey.Challenge).url)).value
        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery for a GET if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, routes.CheckYourAnswersController.onPageLoad(Journey.Challenge).url)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }
  }
}