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
 * Detail for the `ChallengeStarted` explicit audit event, sent when the user presses Continue on
 * "Request a Council Tax band review" (/challenge-reason). Same shape as the live
 * check-council-tax-band ChallengeStarted event: the property fields sit at the top level of the detail.
 * Property fields are only present when the property is already in the session.
 */
final case class ChallengeStartedAuditEvent(
                                             userId: String,
                                             property: Option[SelectedProperty]
                                           )

object ChallengeStartedAuditEvent {

  val AuditType: String = "ChallengeStarted"

  implicit val writes: OWrites[ChallengeStartedAuditEvent] = OWrites { e =>
    Json.obj("userId" -> e.userId) ++ e.property.fold(Json.obj())(Json.toJsObject(_))
  }
}