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

package services.submission

import models._
import models.submission.{ContactPreference, SubmissionPayload}
import pages._
import play.api.libs.json.{JsObject, Json}

import java.time.LocalDate

class SubmissionPayloadBuilderSpec extends JourneyFixtures {

  private val app      = applicationBuilder().build()
  private val builder  = app.injector.instanceOf[SubmissionPayloadBuilder]
  private val registry = app.injector.instanceOf[JourneyRegistry]

  private def build(a: UserAnswers) = builder.build("UFSJ30001EQ", a)

  "SubmissionPayloadBuilder" - {

    "must have a fixture and expected codes for every journey in the registry" in {
      registry.all.map(_.key).toSet mustBe complete.keySet
      registry.all.map(_.key).toSet mustBe expectedCodes.keySet
    }

    registry.all.map(_.key).foreach { key =>
      s"must build journey $key with exactly its codes, and the codes must identify it again" in {
        val payload = build(complete(key)).value
        payload.codes.toSet mustBe expectedCodes(key).toSet
        payload.codes.distinct mustBe payload.codes
        registry.identify(payload).value.key mustBe key
        registry.select(complete(key)).value.key mustBe key
      }
    }

    "must put each question under the category its code names" in {
      val premise = build(complete("J04.2")).value.premises.head
      premise.statements.map(_.code) mustBe Seq("S02", "S01")
      premise.information.map(_.code) mustBe Seq("I06", "I01", "I07", "I08", "I09")
    }

    "must send the plan or the description as I07, depending on the reason, and never both" in {
      val other = set(set(complete("J04.2"), UninhabitableDetailsPage, UninhabitableDetails.Other), UninhabitableDetailsOtherPage, "Condemned")
      val payload = build(other).value
      payload.codes.count(_ == "I07") mustBe 1
      payload.premises.head.information.find(_.code == "I07").value.answer mustBe "Condemned"
      payload.codes.toSet mustBe Set("J04", "S02", "S01", "I06", "I01", "I07", "I08", "I09").--(Set("I08", "I09"))
    }

    "must leave out optional questions that were not answered" in {
      val without = complete("J04.2").remove(UninhabitableDetailsPlanHabitablePage).success.value
        .remove(UninhabitableDetailsPlanPlanningApplicationPage).success.value
      build(without).value.codes.toSet mustBe Set("J04", "S02", "S01", "I06", "I01", "I07")
    }

    "must report a required question that was not answered" in {
      build(complete("J02").remove(WhichBandPage).success.value).left.value mustBe Seq("No answer for P01 (whichBand.heading)")
    }

    "must report when the selections lead to no journey" in {
      build(emptyUserAnswers.set(ContactDetailsPage, contact).success.value).isLeft mustBe true
    }

    "must report missing contact details" in {
      build(complete("J10").remove(ContactDetailsPage).success.value).left.value mustBe Seq("No contact details")
    }

    "must render the question and answer in English, with dates as UTC timestamps and the band as its label" in {
      val payload = build(complete("J03")).value
      val premise = payload.premises.head
      premise.premise.question mustBe "Have you received a Notice of Alteration within the last six months?"
      premise.premise.answer mustBe "Yes"
      premise.information.head.answer mustBe "20260729T000000Z"
      payload.propositions.head.answer mustBe "Band C"
    }

    "must not send (optional) as part of a question" in {
      build(complete("J04.2")).value.premises.head.information.find(_.code == "I08").value.question mustBe
        "What do you need to do to make the property habitable?"
    }

    "must write the agreed JSON shape" in {
      val json = Json.toJson(build(complete("J03")).value).as[JsObject]

      (json \ "submissionId").as[String] mustBe "UFSJ30001EQ"
      (json \ "files").as[Seq[JsObject]] mustBe empty
      (json \ "product" \ "person" \ "communications" \ "taxPayerFirstName").as[String] mustBe "John"
      (json \ "product" \ "person" \ "communications" \ "taxPayerCapacity" \ "code").as[String] mustBe "TXP"
      (json \ "product" \ "person" \ "communications" \ "repCapacity").as[JsObject] mustBe Json.obj("code" -> "REP", "meaning" -> "")
      (json \ "product" \ "person" \ "communications" \ "repFirstName").toOption mustBe None
<<<<<<< HEAD
      (json \ "product" \ "person" \ "city" \ "code").as[String] mustBe "TXP"
      (json \ "product" \ "person" \ "taxPayerCapacity" \ "code").as[String] mustBe "TXP"
=======
      (json \ "product" \ "person" \ "customerCapacity").toOption mustBe None
      (json \ "product" \ "person" \ "taxPayerCapacity").toOption mustBe None
>>>>>>> main
      (json \ "product" \ "person" \ "capacity").toOption mustBe None
      (json \ "product" \ "relationship" \ "class" \ "code").as[String] mustBe "COUNCIL_TAX"
      (json \ "premises" \ 0 \ "unique_statutory_ref").as[String] mustBe "J03"
      Json.parse((json \ "premises" \ 0 \ "statements" \ 0 \ "text").as[String]) mustBe
        Json.obj("question" -> "Tell us why you think the Council Tax band is wrong?", "answer" -> "Neighbours are in a lower band")
      (json \ "premises" \ 0 \ "information" \ 0 \ "unique_statutory_ref").as[String] mustBe "I04"
      (json \ "proposition" \ 0 \ "unique_statutory_ref").as[String] mustBe "P01"
      (json \ "proposition" \ 0 \ "alterations").as[Seq[String]].size mustBe 1
    }

    "must send the user as the council tax payer, and as the rep only when acting for the payer" in {
      val payer = CouncilTaxPayerDetails("Jane", "Smith", "jane@example.com")
      val self  = build(set(complete("J02"), CouncilTaxPayerDetailsPage, payer)).value.communications
      self.taxPayerFirstName mustBe Some("John")
      self.taxPayerContactPreference mustBe Some(ContactPreference(email = true, phone = false, post = false))
      self.taxPayerContactAddress mustBe Some("1 High Street, London, SW1A 1AA")
      self.repFirstName mustBe None

      val acting = build(set(set(complete("J02"), CouncilTaxPayerDetailsPage, payer), CouncilTaxResponsiblePage, CouncilTaxResponsible.ActingFor)).value.communications
      acting.taxPayerFirstName mustBe Some("Jane")
      acting.taxPayerLastName mustBe Some("Smith")
      acting.taxPayerEmail mustBe Some("jane@example.com")
      acting.taxPayerContactPreference mustBe None
      acting.taxPayerContactAddress mustBe None
      acting.repFirstName mustBe Some("John")
      acting.repContactPreference mustBe Some(ContactPreference(email = true, phone = false, post = false))
      acting.repContactAddress mustBe Some("1 High Street, London, SW1A 1AA")

      val actingJson = Json.toJson(build(set(set(complete("J02"), CouncilTaxPayerDetailsPage, payer), CouncilTaxResponsiblePage, CouncilTaxResponsible.ActingFor)).value)
      (actingJson \ "product" \ "person" \ "communications" \ "repFirstName").as[String] mustBe "John"
      (actingJson \ "product" \ "person" \ "communications" \ "taxPayerFirstName").as[String] mustBe "Jane"
    }

    "must send all captured contact information regardless of the preferred contact method" in {
      val full = ContactDetails(
        "John", "Smith", Some("john@example.com"), Some("01234 567890"),
        Some("1 High Street"), Some("Flat 2"), Some("London"), Some("Greater London"), Some("SW1A 1AA"),
        Set.empty
      )

      Seq(Set("email"), Set("phone"), Set("post"), Set("email", "phone", "post")).foreach { preference =>
        val answers = complete("J02").set(ContactDetailsPage, full.copy(value = preference)).success.value
        val comms   = (Json.toJson(build(answers).value) \ "product" \ "person" \ "communications").as[JsObject]

        withClue(s"preference $preference: ") {
          (comms \ "taxPayerFirstName").as[String] mustBe "John"
          (comms \ "taxPayerLastName").as[String] mustBe "Smith"
          (comms \ "taxPayerEmail").as[String] mustBe "john@example.com"
          (comms \ "taxPayerTelephoneNumber").as[String] mustBe "01234 567890"
          (comms \ "taxPayerContactAddress").as[String] mustBe "1 High Street, Flat 2, London, Greater London, SW1A 1AA"
          (comms \ "taxPayerContactPreference").as[JsObject] mustBe Json.obj(
            "email" -> preference("email"), "phone" -> preference("phone"), "post" -> preference("post"))
        }
      }
    }

    "must list the uploaded files, and none when the user has no evidence" in {
      val upload = UploadedEvidence("plan.pdf", "application/pdf", 10L)
      val files  = build(set(set(complete("J01"), HasEvidencePage, true), UploadEvidencePage, Seq(upload))).value.files
      files.map(_.mimeType) mustBe Seq("application/pdf")

      build(set(set(complete("J01"), HasEvidencePage, false), UploadEvidencePage, Seq(upload))).value.files mustBe empty
    }
  }

  "JourneyRegistry" - {

    "must give each journey a unique key and premise code that starts with J" in {
      registry.all.map(_.key).distinct.size mustBe registry.all.size
      registry.all.foreach(_.premise.code must startWith("J"))
    }

    "must give each question a code whose letter is S, I or P, and an English question" in {
      val messages = app.injector.instanceOf[play.api.i18n.MessagesApi].preferred(Seq(play.api.i18n.Lang("en")))
      for (d <- registry.all; q <- d.premise +: d.questions) {
        q.code must fullyMatch regex "[JSIP][0-9]{2}"
        messages.isDefinedAt(q.questionKey) mustBe true
      }
      registry.all.flatMap(_.questions).foreach(_.code.head must (be('S') or be('I') or be('P')))
    }

    "must not reuse a code within a journey unless the questions are alternatives" in {
      registry.all.foreach { d =>
        val answersFor = complete(d.key)
        d.questions.filter(_.applies(answersFor)).map(_.code).distinct.size mustBe d.questions.count(_.applies(answersFor))
      }
    }

    "must select only one journey for each set of answers" in {
      complete.foreach { case (key, answers) =>
        registry.all.filter(_.selected(answers)).map(_.key) mustBe Seq(key)
      }
    }

    "must never fit one set of codes to two journeys" in {
      for (a <- registry.all; b <- registry.all if a.key < b.key && a.premise.code == b.premise.code) {
        val mustHave = a.requiredCodes ++ b.requiredCodes
        val mayHave  = a.allCodes.intersect(b.allCodes)
        withClue(s"${a.key} and ${b.key}: ") { mustHave.subsetOf(mayHave) mustBe false }
      }
    }

    "must reject a payload whose codes fit no journey" in {
      val payload = build(complete("J02")).value
      val extra   = payload.copy(propositions = payload.propositions :+ models.submission.QuestionAnswer("P09", "q", "a"))
      registry.identify(extra).isLeft mustBe true
    }

    "language of the questions" - {
      val welshUser = play.api.i18n.Lang("cy")
      val inWales   = set(complete("J03"), PropertyCountryPage, "Wales")
      val inEngland = set(complete("J03"), PropertyCountryPage, "England")

      "must be Welsh for a property in Wales when the user is using Welsh" in {
        val premise = builder.build("UFSJ30001EQ", inWales, welshUser).value.premises.head.premise
        premise.question must not be "Have you received a Notice of Alteration within the last six months?"
        premise.question mustBe app.injector.instanceOf[play.api.i18n.MessagesApi].preferred(Seq(welshUser))(
          registry.select(inWales).value.premise.questionKey)
      }

      "must be English for a property in Wales when the user is using English" in {
        builder.build("UFSJ30001EQ", inWales).value.premises.head.premise.question mustBe
          "Have you received a Notice of Alteration within the last six months?"
      }

      "must be English for a property in England even when the user is using Welsh" in {
        builder.build("UFSJ30001EQ", inEngland, welshUser).value.premises.head.premise.question mustBe
          "Have you received a Notice of Alteration within the last six months?"
      }

      "must send what the user typed as entered, in either language" in {
        val typed   = set(set(complete("J04.2"), UninhabitableDetailsPage, UninhabitableDetails.Other), UninhabitableDetailsOtherPage, "Condemned")
        val welsh   = set(typed, PropertyCountryPage, "Wales")
        builder.build("UFSJ30001EQ", welsh, welshUser).value.premises.head.information.find(_.code == "I07").value.answer mustBe "Condemned"
      }
    }
  }
}
