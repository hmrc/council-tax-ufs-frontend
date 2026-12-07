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
import play.api.libs.json.{JsObject, Json, OWrites}

/**
 * Detail for the `FormSubmission` explicit audit event, sent when the user clicks 'Confirm and send'.
 *
 * Sent for every attempt, successful or not: `isSuccessful` says which, and a failed attempt carries
 * `failureCategory` and `failureReason`. The property fields sit at the top level of the detail, as in
 * `ChallengeStarted` and `LanguageToggle`, so the same Splunk fields work across all of the events.
 *
 * `submitted` holds the answers the user entered. Answers that were never given, or that no longer apply
 * to the journey they followed, are left out of the JSON rather than sent as empty strings.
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

  implicit val writes: OWrites[FormSubmissionAuditEvent] = OWrites { e =>
    Json.obj(
      "userId"       -> e.userId,
      "challengeId"  -> e.challengeId,
      "language"     -> e.language,
      "isSuccessful" -> e.isSuccessful
    ) ++
      JsObject(e.submitted.toSeq.sortBy(_._1).map { case (name, value) => name -> Json.toJson(value) }) ++
      JsObject(Seq(
        e.isCouncilTaxPayer.map("isCouncilTaxPayer" -> Json.toJson(_)),
        e.failureCategory.map("failureCategory"     -> Json.toJson(_)),
        e.failureReason.map("failureReason"         -> Json.toJson(_))
      ).flatten) ++
      e.property.fold(Json.obj())(Json.toJsObject(_))
  }

  // the date the band should change from is asked by a different page on each journey; only one is ever answered
  private def proposedDateForChangeOfBand(answers: UserAnswers): Option[String] =
    Seq(
      CouncilTaxLiabilityStartDatePage,
      DemolishedDatePage,
      RenoStartDatePage,
      PartDemoDatePage,
      PropertyChangeDatePage,
      DomesticDatePage,
      BusinessDatePage,
      WhenDidChangeHappenPage
    ).flatMap(answers.get(_)).headOption.map(_.toString)

  def from(userId: String, answers: UserAnswers, language: String, result: Either[SubmissionFailure, String]): FormSubmissionAuditEvent = {

    val contact     = answers.get(ContactDetailsPage)
    val payer       = answers.get(CouncilTaxPayerDetailsPage)
    val responsible = answers.get(CouncilTaxResponsiblePage)

    val submitted = Seq(
      "firstName"                   -> contact.map(_.firstName),
      "lastName"                    -> contact.map(_.lastName),
      "email"                       -> contact.flatMap(_.email),
      "phoneNumber"                 -> contact.flatMap(_.phoneNumber),
      // only captured when the user is acting for the council tax payer rather than being them
      "councilTaxPayerFirstName"    -> payer.map(_.firstName),
      "councilTaxPayerLastName"     -> payer.map(_.lastName),
      "councilTaxPayerEmail"        -> payer.map(_.email),
      "yourConnectionToProperty"    -> responsible.map(_.toString),
      "reasonForChallenge"          -> answers.get(ReasonForReviewPage).map(_.toString),
      "physicalChangeType"          -> answers.get(deletionOptionsPage).map(_.toString),
      "whatHasChangedReason"        -> answers.get(WhatHasChangedPage),
      "whatHasChangedDate"          -> answers.get(WhenDidChangeHappenPage).map(_.toString),
      "proposedBand"                -> answers.get(WhichBandPage).map(_.toString),
      "proposedDateForChangeOfBand" -> proposedDateForChangeOfBand(answers)
    ).collect { case (name, Some(value)) if value.trim.nonEmpty => name -> value.trim }.toMap

    FormSubmissionAuditEvent(
      userId          = userId,
      challengeId     = result.fold(_.reference, identity),
      language        = language,
      isSuccessful    = result.isRight,
      failureCategory = result.left.toOption.map(_.category),
      failureReason   = result.left.toOption.map(_.reason),
      // acting for someone who is responsible is not being the payer, so only an outright Yes is true
      isCouncilTaxPayer = responsible.map(_ == CouncilTaxResponsible.Yes),
      property          = answers.get(SelectedPropertyPage),
      submitted         = submitted
    )
  }
}
