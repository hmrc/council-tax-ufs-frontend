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
import play.api.libs.json.{JsNull, Json}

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

    "must record the derelict journey's answers, including why the property cannot be lived in and when" in {
      val derelict =
        UserAnswers("id")
          .set(ReasonForReviewPage, ReasonForReview.Changesaffectedproperty).success.value
          .set(deletionOptionsPage, deletionOptions.Demolished).success.value
          .set(PropertyUninhabitablePage, PropertyUninhabitable.Derelict).success.value
          .set(UninhabitableDetailsPage, UninhabitableDetails.Other).success.value
          .set(UninhabitableDetailsOtherPage, "Roof collapsed").success.value
          .set(UninhabitableDatePage, LocalDate.of(2024, 5, 6)).success.value
          .set(UninhabitableDateLastOccupiedPage, LocalDate.of(2024, 1, 2)).success.value

      val submitted = FormSubmissionAuditEvent.from("Int-1", derelict, "en", Right("HDJ2123F")).submitted

      submitted.get("reasonForChallenge") mustBe Some("changes-affected-property")
      submitted.get("physicalChangeType") mustBe Some("demolished")
      submitted.get("propertyUninhabitableType") mustBe Some("derelict")
      submitted.get("uninhabitableReason") mustBe Some("other")
      submitted.get("uninhabitableReasonDetails") mustBe Some("Roof collapsed")
      submitted.get("uninhabitableDate") mustBe Some("2024-05-06")
      submitted.get("uninhabitableDateLastOccupied") mustBe Some("2024-01-02")
      // the date the property became derelict is the one the band should change from
      submitted.get("proposedDateForChangeOfBand") mustBe Some("2024-05-06")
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

      // fields are always present for Splunk, so the failure details are sent as null on success
      json("failureCategory") mustBe JsNull
      json("failureReason") mustBe JsNull
    }

    "must send the other journey's fields as null, so every field is present in Splunk" in {
      // `answers` follows the band challenge journey, so none of the property changes questions were asked
      val json = Json.toJsObject(FormSubmissionAuditEvent.from("Int-1", answers, "en", Right("HDJ2123F")))

      json("proposedBand") mustBe Json.toJson("bandA")
      Seq(
        "physicalChangeType", "whatHasChangedReason", "whatHasChangedDate",
        "propertyUninhabitableType", "uninhabitableReason", "uninhabitableReasonDetails",
        "uninhabitableDate", "uninhabitableDateLastOccupied", "councilTaxPayerFirstName",
        "currentPropertyOccupier", "propertyOwner"
      ).foreach(field => json(field) mustBe JsNull)
    }

    "must report every attribute the FormSubmission event is specified to carry" in {
      val json = Json.toJsObject(FormSubmissionAuditEvent.from("", UserAnswers("id"), "en", Right("HDJ2123F")))

      json.keys must contain allOf (
        "userId", "address", "postcode", "country", "councilTaxBand", "localAuthorityName",
        "localAuthorityReferenceNumber", "localAuthorityWebsite", "courtCode", "improvementIndicator",
        "mixedUse", "propertyId", "propertyUrl", "withEffectFrom",
        "challengeId", "email", "firstName", "lastName", "phoneNumber", "isCouncilTaxPayer", "language",
        "physicalChangeType", "proposedDateForChangeOfBand", "reasonForChallenge", "whatHasChangedDate",
        "whatHasChangedReason", "yourConnectionToProperty", "proposedBand",
        "currentPropertyOccupier", "propertyOwner",
        "propertyUninhabitableType", "uninhabitableReason", "uninhabitableDate",
        "isSuccessful", "failureCategory", "failureReason"
      )
    }

    "must include the failure details when the submission did not go through" in {
      val failure = SubmissionFailure("HDJ2123F", SubmissionFailure.Validation, "No answer for P01")
      val json    = Json.toJsObject(FormSubmissionAuditEvent.from("Int-1", answers, "en", Left(failure)))

      json("isSuccessful") mustBe Json.toJson(false)
      json("failureCategory") mustBe Json.toJson("validation")
      json("failureReason") mustBe Json.toJson("No answer for P01")
    }

    "must send every other field as null when nothing else is known" in {
      val json = Json.toJsObject(FormSubmissionAuditEvent.from("", UserAnswers("id"), "en", Right("HDJ2123F")))

      val alwaysPresent = Set("userId", "challengeId", "language", "isSuccessful")

      json.keys must contain allElementsOf (alwaysPresent ++ FormSubmissionAuditEvent.fieldNames)
      json.keys must contain allOf ("isCouncilTaxPayer", "failureCategory", "failureReason", "propertyId")
      (json.keys -- alwaysPresent).foreach(key => json(key) mustBe JsNull)
    }
  }
}
