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

import play.api.libs.json.{JsObject, Json, OWrites}

/**
 * Detail for the `FeedbackRequested` explicit audit event, sent when the user is sent to the HMRC feedback
 * service. `origin` is the origin tag (e.g. CTUFS-inpage) and `feedbackUrl` the link they were sent to.
 * `userId` is the internalId when signed in and left out when not, as for LanguageToggle.
 */
final case class FeedbackAuditEvent(
                                     userId: Option[String],
                                     origin: String,
                                     feedbackUrl: String
                                   )

object FeedbackAuditEvent {

  val AuditType: String = "FeedbackRequested"

  implicit val writes: OWrites[FeedbackAuditEvent] = OWrites { e =>
    Json.obj("origin" -> e.origin, "feedbackUrl" -> e.feedbackUrl) ++
      JsObject(e.userId.filter(_.nonEmpty).map("userId" -> Json.toJson(_)).toSeq)
  }
}
