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

import models.SelectedProperty
import play.api.libs.json.{JsObject, Json, OWrites}

/**
 * Detail for the `LanguageToggle` explicit audit event, sent when the user clicks English / Cymraeg.
 * Property fields sit at the top level of the detail, matching the live check-council-tax-band events.
 * `pageUrl` and `languageSelected` are always present; `searchedPostcode` and `property` only when
 * already known in the session (empty values are left out of the JSON).
 * `userId` is the internalId when signed in and blank when not, as for PropertySearch: the mdtp sessionId
 * is not a user identifier.
 * `searchedPostcode` is what the user typed in their latest search (may be partial);
 * `property.postcode` is the selected property's own postcode, from the API.
 */
final case class LanguageToggleAuditEvent(
                                           userId: Option[String],
                                           pageUrl: String,
                                           languageSelected: String,
                                           searchedPostcode: Option[String],
                                           property: Option[SelectedProperty]
                                         )

object LanguageToggleAuditEvent {

  val AuditType: String = "LanguageToggle"

  implicit val writes: OWrites[LanguageToggleAuditEvent] = OWrites { e =>
    Json.obj(
      "pageUrl"          -> e.pageUrl,
      "languageSelected" -> e.languageSelected
    ) ++
      JsObject(Seq(e.userId.map("userId" -> Json.toJson(_)), e.searchedPostcode.map("searchedPostcode" -> Json.toJson(_))).flatten) ++
      e.property.fold(Json.obj())(Json.toJsObject(_))
  }
}