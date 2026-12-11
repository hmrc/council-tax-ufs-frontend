/*
 * Copyright 2026 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package models.submission

import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import play.api.libs.json.{JsObject, Json}

/** Checks our enquiry JSON against bridge-integration's JOB_01 acceptance test request. */
class SubmissionPayloadSpec extends AnyFreeSpec with Matchers {

  private val payload = SubmissionPayload(
    submissionId = "1234567",
    submissionDate = "20261211T000000Z",
    files = Nil,
    communications = Communications(
      taxPayerFirstName = Some("John"),
      taxPayerLastName = Some("Smith"),
      taxPayerEmail = Some("john.smith@test.com")
    ),
    premises = Seq(
      Premise(
        premise = QuestionAnswer(
          "J01",
          "How long have you been responsible for paying Council Tax on the property?",
          "Less than six months"
        ),
        statements = Seq(
          QuestionAnswer(
            "S01",
            "Tell us why you think the Council Tax band is wrong?",
            "Similar neighbouring properties of the same size and type are in a lower Council Tax Band"
          )
        ),
        information = Seq(
          QuestionAnswer(
            "I01",
            "When did you first become the taxpayer of the property",
            "02/08/2026"
          )
        )
      )
    ),
    propositions = Seq(
      QuestionAnswer(
        "P01",
        "What do you think your property's Council Tax band should be?",
        "Band C"
      ),
      QuestionAnswer(
        "P02",
        "When did you become responsible for paying Council Tax for your home?",
        "20260701T000000Z"
      )
    )
  )

  private val json = Json.toJson(payload).as[JsObject]

  "SubmissionPayload, compared with bridge-integration's JOB_01 acceptance test" - {

    "must send the premises exactly as JOB_01 does" in {
      (json \ "premises").get mustBe Json.arr(
        Json.obj(
          "unique_statutory_ref" -> "J01",
          "text" -> """{"Question":"How long have you been responsible for paying Council Tax on the property?","Answer":"Less than six months"}""",
          "statements" -> Json.arr(
            Json.obj(
              "unique_statutory_ref" -> "S01",
              "text" -> """{"Question":"Tell us why you think the Council Tax band is wrong?","Answer":"Similar neighbouring properties of the same size and type are in a lower Council Tax Band"}"""
            )
          ),
          "information" -> Json.arr(
            Json.obj(
              "unique_statutory_ref" -> "I01",
              "text" -> """{"Question":"When did you first become the taxpayer of the property","Answer":"02/08/2026"}"""
            )
          )
        )
      )
    }

    "must send the propositions exactly as JOB_01 does" in {
      (json \ "proposition").get mustBe Json.arr(
        Json.obj(
          "unique_statutory_ref" -> "P01",
          "alterations" -> Json.arr(
            """{"Question":"What do you think your property's Council Tax band should be?","Answer":"Band C"}"""
          )
        ),
        Json.obj(
          "unique_statutory_ref" -> "P02",
          "alterations" -> Json.arr(
            """{"Question":"When did you become responsible for paying Council Tax for your home?","Answer":"20260701T000000Z"}"""
          )
        )
      )
    }

    "must hold each question and answer as well-formed JSON with uppercase keys" in {
      val texts =
        (json \ "premises" \\ "text").map(_.as[String]) ++
          (json \ "premises" \\ "statements").flatMap(_ \\ "text").map(_.as[String]) ++
          (json \ "premises" \\ "information").flatMap(_ \\ "text").map(_.as[String]) ++
          (json \ "proposition" \\ "alterations").flatMap(_.as[Seq[String]])

      texts must have size 5

      texts.foreach { text =>
        Json.parse(text).as[JsObject].keys mustBe Set("Question", "Answer")
      }
    }

    "must send the person in the shape bridge-integration 0.71.0 reads" in {
      val person = (json \ "product" \ "person").as[JsObject]

      person.keys mustBe Set("communications")

      (person \ "communications" \ "taxPayerCapacity").get mustBe
        Json.obj("code" -> "TXP", "meaning" -> "Council Tax Payer")

      (person \ "communications" \ "taxPayerFirstName").as[String] mustBe "John"

      (person \ "communications" \ "taxPayerLastName").as[String] mustBe "Smith"

      (person \ "communications" \ "taxPayerEmail").as[String] mustBe "john.smith@test.com"
    }

    "must send the contact preference as an email, phone and post object" in {
      val withPreference = payload.copy(
        communications = payload.communications.copy(
          taxPayerContactPreference = ContactPreference.fromSelection(
            Set("email", "phone")
          )
        )
      )

      (Json.toJson(withPreference) \ "product" \ "person" \ "communications" \ "taxPayerContactPreference").get mustBe
        Json.obj(
          "email" -> true,
          "phone" -> true,
          "post" -> false
        )
    }
  }
}