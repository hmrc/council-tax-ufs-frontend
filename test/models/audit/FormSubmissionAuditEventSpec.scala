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

package models.audit

import models._
import models.submission.SubmissionFailure
import org.scalatest.TryValues
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import pages._
import play.api.libs.json.Json

import java.time.LocalDate

class FormSubmissionAuditEventSpec extends AnyFreeSpec with Matchers with TryValues {

  private val property = SelectedProperty(
    propertyId                    = "PROP-1",
    address                       = Some("1 Test Street, Manchester, M4 4AY"),
    postcode                      = Some("M4 4AY"),
    councilTaxBand                = Some("B"),
    country                       = Some("England"),
    localAuthorityName            = Some("Sandwell"),
    localAuthorityReferenceNumber = Some("REF-9"),
    localAuthorityWebsite         = Some("https://www.sandwell.gov.uk"),
    courtCode                     = Some("COURT-1"),
    improvementIndicator          = Some("No"),
    mixedUse                      = Some("No"),
    withEffectFrom                = Some("1993-04-01"),
    propertyUrl                   = "/council-tax-ufs/property/PROP-1"
  )

  private val contact = ContactDetails("Rami", "Hassan", Some("rami@example.com"), Some("07123456789"), None, None, None, None, None, Set("email"))

  private def answers: UserAnswers =
    UserAnswers("id")
      .set(SelectedPropertyPage, property).success.value
      .set(ContactDetailsPage, contact).success.value
      .set(CouncilTaxResponsiblePage, CouncilTaxResponsible.Yes).success.value
      .set(ReasonForReviewPage, ReasonForReview.Bandiswrong).success.value
      .set(WhichBandPage, WhichBand.values.head).success.value
      .set(CouncilTaxLiabilityStartDatePage, LocalDate.of(2026, 10, 1)).success.value

  "from" - {

    "must record the reference as the challengeId and mark a successful submission" in {
      val event = FormSubmissionAuditEvent.from("Int-1", answers, "en", Right("HDJ2123F"))

      event.challengeId mustBe "HDJ2123F"
      event.isSuccessful mustBe true
      event.failureCategory mustBe None
      event.failureReason mustBe None
    }

    "must record the category and reason of a failed submission, still against its reference" in {
      val failure = SubmissionFailure("HDJ2123F", SubmissionFailure.Downstream, "Downstream returned HTTP 400")
      val event   = FormSubmissionAuditEvent.from("Int-1", answers, "en", Left(failure))

      event.challengeId mustBe "HDJ2123F"
      event.isSuccessful mustBe false
      event.failureCategory mustBe Some(SubmissionFailure.Downstream)
      event.failureReason mustBe Some("Downstream returned HTTP 400")
    }

    "must treat only an outright Yes as being the council tax payer" in {
      def payer(answer: CouncilTaxResponsible): Option[Boolean] =
        FormSubmissionAuditEvent.from(
          "Int-1",
          UserAnswers("id").set(CouncilTaxResponsiblePage, answer).success.value,
          "en",
          Right("HDJ2123F")
        ).isCouncilTaxPayer

      payer(CouncilTaxResponsible.Yes) mustBe Some(true)
      payer(CouncilTaxResponsible.No) mustBe Some(false)
      payer(CouncilTaxResponsible.ActingFor) mustBe Some(false)
    }

    "must leave isCouncilTaxPayer out when the question was not answered" in {
      FormSubmissionAuditEvent.from("Int-1", UserAnswers("id"), "en", Right("HDJ2123F")).isCouncilTaxPayer mustBe None
    }

    "must take the proposed date for the change of band from whichever journey's date page was answered" in {
      val event = FormSubmissionAuditEvent.from(
        "Int-1",
        UserAnswers("id").set(DemolishedDatePage, LocalDate.of(2025, 2, 3)).success.value,
        "en",
        Right("HDJ2123F")
      )

      event.submitted.get("proposedDateForChangeOfBand") mustBe Some("2025-02-03")
    }

    "must leave out answers that were never given" in {
      val event = FormSubmissionAuditEvent.from("Int-1", UserAnswers("id"), "en", Right("HDJ2123F"))

      event.submitted mustBe empty
      event.property mustBe None
    }
  }

  "writes" - {

    "must put the property details, the submitted answers and the outcome at the top level of the detail" in {
      val json = Json.toJsObject(FormSubmissionAuditEvent.from("Int-1", answers, "cy", Right("HDJ2123F")))

      json("userId") mustBe Json.toJson("Int-1")
      json("challengeId") mustBe Json.toJson("HDJ2123F")
      json("language") mustBe Json.toJson("cy")
      json("isSuccessful") mustBe Json.toJson(true)
      json("isCouncilTaxPayer") mustBe Json.toJson(true)

      // property fields are flattened, as in ChallengeStarted and LanguageToggle
      json("propertyId") mustBe Json.toJson("PROP-1")
      json("postcode") mustBe Json.toJson("M4 4AY")
      json("councilTaxBand") mustBe Json.toJson("B")
      json("localAuthorityReferenceNumber") mustBe Json.toJson("REF-9")
      json("courtCode") mustBe Json.toJson("COURT-1")
      json("propertyUrl") mustBe Json.toJson("/council-tax-ufs/property/PROP-1")

      // user-entered answers sit alongside them
      json("firstName") mustBe Json.toJson("Rami")
      json("lastName") mustBe Json.toJson("Hassan")
      json("email") mustBe Json.toJson("rami@example.com")
      json("phoneNumber") mustBe Json.toJson("07123456789")
      json("proposedDateForChangeOfBand") mustBe Json.toJson("2026-10-01")

      json.keys must not contain "failureCategory"
      json.keys must not contain "failureReason"
    }

    "must include the failure details when the submission did not go through" in {
      val failure = SubmissionFailure("HDJ2123F", SubmissionFailure.Validation, "No answer for P01")
      val json    = Json.toJsObject(FormSubmissionAuditEvent.from("Int-1", answers, "en", Left(failure)))

      json("isSuccessful") mustBe Json.toJson(false)
      json("failureCategory") mustBe Json.toJson("validation")
      json("failureReason") mustBe Json.toJson("No answer for P01")
    }

    "must send only the four always-present fields when nothing else is known" in {
      val json = Json.toJsObject(FormSubmissionAuditEvent.from("", UserAnswers("id"), "en", Right("HDJ2123F")))

      json.keys mustBe Set("userId", "challengeId", "language", "isSuccessful")
    }
  }
}
