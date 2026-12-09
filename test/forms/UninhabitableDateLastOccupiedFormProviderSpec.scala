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

import forms.behaviours.DateBehaviours
import play.api.data.FormError
import play.api.i18n.Messages
import play.api.test.Helpers.stubMessages

import java.time.{LocalDate, ZoneOffset}

class UninhabitableDateLastOccupiedFormProviderSpec extends DateBehaviours {

  private implicit val messages: Messages = stubMessages()
  private val form = new UninhabitableDateLastOccupiedFormProvider()()

  private val today = LocalDate.now(ZoneOffset.UTC)

  ".value" - {

    behave like dateField(form, "value", datesBetween(min = LocalDate.of(1993, 4, 1), max = today))

    behave like mandatoryDateField(form, "value", "uninhabitableDateLastOccupied.error.required.all")

    behave like dateFieldWithMax(form, "value", today, FormError("value", "uninhabitableDateLastOccupied.error.future"))

    behave like dateFieldWithMin(form, "value", LocalDate.of(1993, 4, 1),
      FormError("value", "uninhabitableDateLastOccupied.error.minimum"))

    "must reject a date before 1 April 1993, as Council Tax banding started then" in {

      val result = form.bind(Map("value.day" -> "31", "value.month" -> "3", "value.year" -> "1993"))

      result.errors must contain only FormError("value", "uninhabitableDateLastOccupied.error.minimum")
    }

    "must reject a date that is not real" in {

      val result = form.bind(Map("value.day" -> "31", "value.month" -> "2", "value.year" -> "2024"))

      result.errors must contain only FormError("value", "uninhabitableDateLastOccupied.error.invalid")
    }
  }

  "when the date the property became uninhabitable is known" - {

    val uninhabitable = LocalDate.of(2025, 6, 15)
    val bounded       = new UninhabitableDateLastOccupiedFormProvider()(Some(uninhabitable))

    def bind(date: LocalDate) =
      bounded.bind(Map("value.day" -> date.getDayOfMonth.toString, "value.month" -> date.getMonthValue.toString, "value.year" -> date.getYear.toString))

    "must reject a date after it, as nobody can have lived there once it could not be lived in" in {
      bind(uninhabitable.plusDays(1)).errors must contain only
        FormError("value", "uninhabitableDateLastOccupied.error.afterUninhabitable")
    }

    "must accept that date itself" in {
      bind(uninhabitable).errors mustBe empty
    }

    "must accept a date before it" in {
      bind(uninhabitable.minusDays(1)).errors mustBe empty
    }

    "must report a future date as being in the future rather than as being after it" in {
      new UninhabitableDateLastOccupiedFormProvider()(Some(today))
        .bind(Map("value.day" -> today.plusDays(1).getDayOfMonth.toString,
                  "value.month" -> today.plusDays(1).getMonthValue.toString,
                  "value.year" -> today.plusDays(1).getYear.toString))
        .errors must contain only FormError("value", "uninhabitableDateLastOccupied.error.future")
    }

    "must only check the bounds that do not depend on it when it is not known" in {
      new UninhabitableDateLastOccupiedFormProvider()(None)
        .bind(Map("value.day" -> "1", "value.month" -> "1", "value.year" -> "1994")).errors mustBe empty
    }
  }
}
