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

import models.submission.SubmissionFailure
import models.{CouncilTaxResponsible, SelectedProperty, UserAnswers}
import pages._
import play.api.libs.json.{JsNull, JsObject, JsString, JsValue, Json, OWrites}

/**
 * Detail for the `FormSubmission` explicit audit event, sent when the user clicks 'Confirm and send'.
 *
 * Sent for every attempt, successful or not: `isSuccessful` says which, and a failed attempt carries
 * `failureCategory` and `failureReason`. The property fields sit at the top level of the detail, as in
 * `ChallengeStarted` and `LanguageToggle`, so the same Splunk fields work across all of the events.
 *
 * `submitted` holds the answers the user entered. Every question either journey can ask is reported,
 * and a question that was not asked on the path the user took, or was left blank, is sent as `null`
 * rather than dropped, so each field is present in Splunk for every submission.
 */
final case class FormSubmissionAuditEvent(
                                           userId: String,
                                           challengeId: String,
                                           language: String,
                                           isSuccessful: Boolean,
                                           failureCategory: Option[String],
                                           failureReason: Option[String],
                                           isCouncilTaxPayer: Option[Boolean],
                                           property: Option[SelectedProperty],
                                           submitted: Map[String, String]
                                         )

object FormSubmissionAuditEvent {

  val AuditType: String = "FormSubmission"

  // the order the contact details page lists the preferred ways of being contacted in
  private val contactMethodOrder = Seq("email", "phone", "post")

  private def text(value: Option[String]): JsValue = value.fold[JsValue](JsNull)(JsString(_))

  private def flag(value: Option[Boolean]): JsValue = value.fold[JsValue](JsNull)(Json.toJson(_))

  /** The property fields, which come from the API rather than the user, flattened as in the other events. */
  private def propertyFields(property: Option[SelectedProperty]): Seq[(String, JsValue)] =
    Seq(
      "propertyId"                    -> property.map(_.propertyId),
      "address"                       -> property.flatMap(_.address),
      "postcode"                      -> property.flatMap(_.postcode),
      "councilTaxBand"                -> property.flatMap(_.councilTaxBand),
      "country"                       -> property.flatMap(_.country),
      "localAuthorityName"            -> property.flatMap(_.localAuthorityName),
      "localAuthorityReferenceNumber" -> property.flatMap(_.localAuthorityReferenceNumber),
      "localAuthorityWebsite"         -> property.flatMap(_.localAuthorityWebsite),
      "courtCode"                     -> property.flatMap(_.courtCode),
      "improvementIndicator"          -> property.flatMap(_.improvementIndicator),
      "mixedUse"                      -> property.flatMap(_.mixedUse),
      "withEffectFrom"                -> property.flatMap(_.withEffectFrom),
      "propertyUrl"                   -> property.map(_.propertyUrl)
    ).map { case (name, value) => name -> text(value) }

  implicit val writes: OWrites[FormSubmissionAuditEvent] = OWrites { e =>
    Json.obj(
      "userId"       -> e.userId,
      "challengeId"  -> e.challengeId,
      "language"     -> e.language,
      "isSuccessful" -> e.isSuccessful
    ) ++
      JsObject(Seq(
        "isCouncilTaxPayer" -> flag(e.isCouncilTaxPayer),
        "failureCategory"   -> text(e.failureCategory),
        "failureReason"     -> text(e.failureReason)
      )) ++
      JsObject(propertyFields(e.property)) ++
      JsObject(fieldNames.map(name => name -> text(e.submitted.get(name))))
  }

  // the date the band should change from is asked by a different page on each journey; only one is ever answered
  private def proposedDateForChangeOfBand(answers: UserAnswers): Option[String] =
    Seq(
      CouncilTaxLiabilityStartDatePage,
      DemolishedDatePage,
      UninhabitableDatePage,
      RenoStartDatePage,
      PartDemoDatePage,
      PropertyChangeDatePage,
      DomesticDatePage,
      BusinessDatePage,
      WhenDidChangeHappenPage
    ).flatMap(answers.get(_)).headOption.map(_.toString)

  /**
   * Every answer either journey can ask for, in the order the questions are asked. Unanswered questions
   * keep their place as a `None` so that [[fieldNames]] stays in step with what `from` collects.
   */
  private def answerFields(answers: UserAnswers): Seq[(String, Option[String])] = {

    val contact     = answers.get(ContactDetailsPage)
    val payer       = answers.get(CouncilTaxPayerDetailsPage)
    val responsible = answers.get(CouncilTaxResponsiblePage)
    val evidence    = answers.get(UploadEvidencePage)

    Seq(
      // asked on both journeys
      "reasonForChallenge"        -> answers.get(ReasonForReviewPage).map(_.toString),
      "yourConnectionToProperty"  -> responsible.map(_.toString),
      // named by the FormSubmission audit spec, but no page in this service asks either question yet, so these
      // are always null; they are kept so the Splunk fields exist and match the other council tax services
      "currentPropertyOccupier"   -> None,
      "propertyOwner"             -> None,
      // only captured when the user is acting for the council tax payer rather than being them
      "councilTaxPayerFirstName"  -> payer.map(_.firstName),
      "councilTaxPayerLastName"   -> payer.map(_.lastName),
      "councilTaxPayerEmail"      -> payer.map(_.email),
      "firstName"                 -> contact.map(_.firstName),
      "lastName"                  -> contact.map(_.lastName),
      "email"                     -> contact.flatMap(_.email),
      "phoneNumber"               -> contact.flatMap(_.phoneNumber),
      "addressLine1"              -> contact.flatMap(_.addressLine1),
      "addressLine2"              -> contact.flatMap(_.addressLine2),
      "townOrCity"                -> contact.flatMap(_.townOrCity),
      "county"                    -> contact.flatMap(_.county),
      // the contact's own postcode, which is not the property's
      "contactPostcode"           -> contact.flatMap(_.postcode),
      "preferredContactMethods"   -> contact.map(c => contactMethodOrder.filter(c.value.contains).mkString(",")),
      "hasEvidence"               -> answers.get(HasEvidencePage).map(_.toString),
      "evidenceFileNames"         -> evidence.map(_.map(_.fileName).mkString(",")),
      "evidenceFileCount"         -> evidence.map(_.size.toString),

      // the band challenge journey
      "timeResponsibleForCouncilTax" -> answers.get(scenarioResponsiblePage).map(_.toString),
      "hasNoticeOfAlteration"        -> answers.get(noticeAlterationPage).map(_.toString),
      "noticeOfAlterationDate"       -> answers.get(DateNoticePage).map(_.toString),
      "councilTaxLiabilityStartDate" -> answers.get(CouncilTaxLiabilityStartDatePage).map(_.toString),
      "whyBandIsWrong"               -> answers.get(WhyBandIsWrongPage),
      "proposedBand"                 -> answers.get(WhichBandPage).map(_.toString),

      // the property changes journeys: what has changed, then the questions that follow the answer given
      "physicalChangeType"      -> answers.get(deletionOptionsPage).map(_.toString),
      "whatHasChangedReason"    -> answers.get(WhatHasChangedPage),
      "whatHasChangedDate"      -> answers.get(WhenDidChangeHappenPage).map(_.toString),
      "propertySplitOrMerge"    -> answers.get(PropertySplitOrMergePage).map(_.toString),
      "propertyChangeDetails"   -> answers.get(PropertyChangeDetailsPage),
      "propertyChangeDate"      -> answers.get(PropertyChangeDatePage).map(_.toString),
      // 'Choose which applies to your property'
      "propertyUninhabitableType" -> answers.get(PropertyUninhabitablePage).map(_.toString),
      // 'Why you think the property cannot be lived in', and the free text behind its 'Other' answer
      "uninhabitableReason"        -> answers.get(UninhabitableDetailsPage).map(_.toString),
      "uninhabitableReasonDetails" -> answers.get(UninhabitableDetailsOtherPage),
      // 'Date the property became derelict or could not be lived in'
      "uninhabitableDate"             -> answers.get(UninhabitableDatePage).map(_.toString),
      "uninhabitableDateLastOccupied" -> answers.get(UninhabitableDateLastOccupiedPage).map(_.toString),
      "uninhabitablePlan"                    -> answers.get(UninhabitableDetailsPlanPage),
      "uninhabitablePlanHabitable"           -> answers.get(UninhabitableDetailsPlanHabitablePage),
      "uninhabitablePlanPlanningApplication" -> answers.get(UninhabitableDetailsPlanPlanningApplicationPage),
      "demolishedDate"     -> answers.get(DemolishedDatePage).map(_.toString),
      "demolishedDetails"  -> answers.get(DemolishedDetailsPage),
      "renoStartDate"      -> answers.get(RenoStartDatePage).map(_.toString),
      "renoCompletionDate" -> answers.get(RenoCompletionDatePage).map(_.toString),
      "renoDetails"        -> answers.get(RenoDetailsPage),
      "partDemoDate"       -> answers.get(PartDemoDatePage).map(_.toString),
      "partDemoDetails"    -> answers.get(PartDemoDetailsPage),
      "changeOfUse"        -> answers.get(ChangeOfUsePage).map(_.toString),
      "domesticParts"      -> answers.get(DomesticPartsPage),
      "domesticDate"       -> answers.get(DomesticDatePage).map(_.toString),
      "businessParts"      -> answers.get(BusinessPartsPage),
      "businessDate"       -> answers.get(BusinessDatePage).map(_.toString),
      "addressChanged"     -> answers.get(AddressChangedPage),

      // whichever of the dates above is the one the band should change from
      "proposedDateForChangeOfBand" -> proposedDateForChangeOfBand(answers)
    )
  }

  /** Every answer field the event reports, so the ones not answered can still be sent as `null`. */
  val fieldNames: Seq[String] = answerFields(UserAnswers("")).map(_._1)

  def from(userId: String, answers: UserAnswers, language: String, result: Either[SubmissionFailure, String]): FormSubmissionAuditEvent = {

    val submitted = answerFields(answers)
      .collect { case (name, Some(value)) if value.trim.nonEmpty => name -> value.trim }
      .toMap

    FormSubmissionAuditEvent(
      userId          = userId,
      challengeId     = result.fold(_.reference, identity),
      language        = language,
      isSuccessful    = result.isRight,
      failureCategory = result.left.toOption.map(_.category),
      failureReason   = result.left.toOption.map(_.reason),
      // acting for someone who is responsible is not being the payer, so only an outright Yes is true
      isCouncilTaxPayer = answers.get(CouncilTaxResponsiblePage).map(_ == CouncilTaxResponsible.Yes),
      property          = answers.get(SelectedPropertyPage),
      submitted         = submitted
    )
  }
}
