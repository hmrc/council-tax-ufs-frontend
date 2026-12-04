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

package forms

import forms.behaviours.StringFieldBehaviours
import org.scalacheck.Gen
import play.api.data.FormError

class ContactDetailsFormProviderSpec extends StringFieldBehaviours {

  val form = new ContactDetailsFormProvider()()

  // names only allow letters, spaces, hyphens and apostrophes
  private val validNames: Gen[String] =
    Gen.choose(1, 100).flatMap(n => Gen.listOfN(n, Gen.alphaChar).map(_.mkString))

  private val tooLongNames: Gen[String] =
    Gen.choose(101, 200).flatMap(n => Gen.listOfN(n, Gen.alphaChar).map(_.mkString))

  ".firstName" - {

    val fieldName = "firstName"
    val requiredKey = "contactDetails.error.firstName.required"
    val lengthKey = "contactDetails.error.firstName.length"
    val maxLength = 100

    behave like fieldThatBindsValidData(
      form,
      fieldName,
      validNames
    )

    s"not bind strings longer than $maxLength characters" in {
      forAll(tooLongNames -> "longString") { (string: String) =>
        form.bind(Map(fieldName -> string)).apply(fieldName).errors must contain only FormError(fieldName, lengthKey)
      }
    }

    behave like mandatoryField(
      form,
      fieldName,
      requiredError = FormError(fieldName, requiredKey)
    )
  }

  ".lastName" - {

    val fieldName = "lastName"
    val requiredKey = "contactDetails.error.lastName.required"
    val lengthKey = "contactDetails.error.lastName.length"
    val maxLength = 100

    behave like fieldThatBindsValidData(
      form,
      fieldName,
      validNames
    )

    s"not bind strings longer than $maxLength characters" in {
      forAll(tooLongNames -> "longString") { (string: String) =>
        form.bind(Map(fieldName -> string)).apply(fieldName).errors must contain only FormError(fieldName, lengthKey)
      }
    }

    behave like mandatoryField(
      form,
      fieldName,
      requiredError = FormError(fieldName, requiredKey)
    )
  }

  private val completeData = Map(
    "firstName"    -> "John",
    "lastName"     -> "Smith",
    "email"        -> "john@example.com",
    "phoneNumber"  -> "01234 567890",
    "addressLine1" -> "1 High Street",
    "townOrCity"   -> "London",
    "postcode"     -> "SW1A 1AA"
  )

  private val requiredContactFields = Seq(
    "email"        -> "contactDetails.error.email.required",
    "phoneNumber"  -> "contactDetails.error.phoneNumber.required",
    "addressLine1" -> "contactDetails.error.addressLine1.required",
    "townOrCity"   -> "contactDetails.error.townOrCity.required",
    "postcode"     -> "contactDetails.error.postcode.required"
  )

  private val preferences = Seq(
    Map("value[0]" -> "email"),
    Map("value[0]" -> "phone"),
    Map("value[0]" -> "post"),
    Map("value[0]" -> "email", "value[1]" -> "phone", "value[2]" -> "post")
  )

  "contact fields" - {

    "must bind when every contact field is filled in, whichever preference is selected" in {
      preferences.foreach { preference =>
        val result = form.bind(completeData ++ preference)
        withClue(s"preference $preference: ") {
          result.errors mustBe empty
        }
      }
    }

    "must all be mandatory regardless of the preference selected" in {
      for {
        preference              <- preferences
        (field, requiredKey)    <- requiredContactFields
        blank                   <- Seq("", "   ")
      } {
        val result = form.bind(completeData ++ preference + (field -> blank))
        withClue(s"field $field, preference $preference: ") {
          result.errors mustBe Seq(FormError(field, requiredKey))
        }
      }
    }

    "must report every missing contact field when only a name and preference are given" in {
      val result = form.bind(Map("firstName" -> "John", "lastName" -> "Smith", "value[0]" -> "email"))
      result.errors.map(e => e.key -> e.message) must contain theSameElementsAs requiredContactFields
    }

    "must leave address line 2 and county optional" in {
      val result = form.bind(completeData ++ preferences.head)
      result.errors mustBe empty
      result.value.value.addressLine2 mustBe None
      result.value.value.county mustBe None
    }

    "must still require a contact preference" in {
      form.bind(completeData).errors.map(_.message) mustBe Seq("contactDetails.error.value.required")
    }
  }
}
