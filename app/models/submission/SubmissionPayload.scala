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

package models.submission

import play.api.libs.json._

/** One answered question, identified by its JSIP code (J01, S01, P02, I04 ...). */
final case class QuestionAnswer(code: String, question: String, answer: String) {

  // the receiving side expects each question and answer as a JSON document held in a string
  def text: String = Json.stringify(Json.obj("question" -> question, "answer" -> answer))
}

final case class SubmissionFile(mimeType: String, label: String, pointer: Option[String])

/** How the person would like to be contacted, as bridge-integration's `CommunicationPreference` expects it. */
final case class ContactPreference(email: Boolean, phone: Boolean, post: Boolean)

object ContactPreference {
  implicit val format: OFormat[ContactPreference] = Json.format[ContactPreference]

  def fromSelection(selected: Set[String]): Option[ContactPreference] =
    Option.when(selected.nonEmpty)(ContactPreference(selected("email"), selected("phone"), selected("post")))
}

/** The people on the enquiry, as bridge-integration's `Communications` expects them.
  *
  * The council tax payer is always the main person. The rep is only set when the user is acting for the
  * council tax payer; bridge-integration adds the representative as a second person only when `repFirstName` is set.
  */
final case class Communications(
  taxPayerFirstName: Option[String],
  taxPayerLastName: Option[String],
  taxPayerEmail: Option[String] = None,
  taxPayerTelephoneNumber: Option[String] = None,
  taxPayerContactPreference: Option[ContactPreference] = None,
  taxPayerContactAddress: Option[String] = None,
  repFirstName: Option[String] = None,
  repLastName: Option[String] = None,
  repEmail: Option[String] = None,
  repTelephoneNumber: Option[String] = None,
  repContactPreference: Option[ContactPreference] = None,
  repContactAddress: Option[String] = None
)

final case class Premise(premise: QuestionAnswer, statements: Seq[QuestionAnswer], information: Seq[QuestionAnswer])

final case class SubmissionPayload(
  submissionId: String,
  submissionDate: String,
  files: Seq[SubmissionFile],
  communications: Communications,
  premises: Seq[Premise],
  propositions: Seq[QuestionAnswer]
) {
  def codes: Seq[String] =
    premises.flatMap(p => p.premise.code +: (p.statements ++ p.information).map(_.code)) ++ propositions.map(_.code)
}

object SubmissionPayload {

  // capacity and relationship are fixed for now; they may become dynamic or be dropped
  private val customerCapacity: JsObject = Json.obj("code" -> "TXP", "meaning" -> "Council Tax Payer")

  private val relationship: JsObject = Json.obj(
    "manifestation" -> Json.obj(
      "artifact_code" -> "CTB",
      "protodata_ptr" -> "https://www.sandwell.gov.uk/council-tax/council-tax-bill-explained"
    ),
    "type"  -> Json.obj("code" -> "LIB", "meaning" -> "Acts on behalf of taxpayer"),
    "class" -> Json.obj("code" -> "COUNCIL_TAX", "meaning" -> "Council Tax Challenge")
  )

  private def ref(qa: QuestionAnswer): JsObject =
    Json.obj("unique_statutory_ref" -> qa.code, "text" -> qa.text)

  private val fileWrites: Writes[SubmissionFile] = Writes { f =>
    Json.obj(
      "node"       -> JsNull,
      "mime_type"  -> f.mimeType,
      "label"      -> f.label,
      "is_pointer" -> true,
      "pointer"    -> f.pointer.fold[JsValue](JsNull)(JsString(_)),
      "data"       -> JsNull
    )
  }

  private val repCapacity: JsObject = Json.obj("code" -> "REP", "meaning" -> "")

  private def communicationsJson(c: Communications): JsObject = {
    def fields(entries: (String, Option[JsValue])*): JsObject =
      JsObject(entries.collect { case (key, Some(value)) => key -> value })

    def str(value: Option[String]): Option[JsValue] = value.map(JsString(_))

    Json.obj("repCapacity" -> repCapacity, "taxPayerCapacity" -> customerCapacity) ++ fields(
      "repFirstName"              -> str(c.repFirstName),
      "repLastName"               -> str(c.repLastName),
      "repEmail"                  -> str(c.repEmail),
      "repTelephoneNumber"        -> str(c.repTelephoneNumber),
      "repContactPreference"      -> c.repContactPreference.map(Json.toJson(_)),
      "repContactAddress"         -> str(c.repContactAddress),
      "taxPayerFirstName"         -> str(c.taxPayerFirstName),
      "taxPayerLastName"          -> str(c.taxPayerLastName),
      "taxPayerEmail"             -> str(c.taxPayerEmail),
      "taxPayerTelephoneNumber"   -> str(c.taxPayerTelephoneNumber),
      "taxPayerContactPreference" -> c.taxPayerContactPreference.map(Json.toJson(_)),
      "taxPayerContactAddress"    -> str(c.taxPayerContactAddress)
    )
  }

  // the council tax payer's capacity is sent in communications.taxPayerCapacity only; person.taxPayerCapacity is optional in bridge-integration
  private def personJson(c: Communications): JsObject =
    Json.obj(
      "communications"   -> communicationsJson(c)
    )

  implicit val writes: OWrites[SubmissionPayload] = OWrites { p =>
    Json.obj(
      "submissionId"    -> p.submissionId,
      "submission_date" -> p.submissionDate,
      "files"           -> Json.toJson(p.files)(Writes.seq(fileWrites)),
      "product" -> Json.obj(
        "person"       -> personJson(p.communications),
        "relationship" -> relationship
      ),
      "premises" -> p.premises.map { pr =>
        ref(pr.premise) ++ Json.obj(
          "statements"  -> pr.statements.map(ref),
          "information" -> pr.information.map(ref)
        )
      },
      "proposition" -> p.propositions.map(qa => Json.obj("unique_statutory_ref" -> qa.code, "alterations" -> Json.arr(qa.text)))
    )
  }
}
