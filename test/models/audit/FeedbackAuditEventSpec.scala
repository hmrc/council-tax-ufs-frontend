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

import models.FeedbackOrigin
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import play.api.libs.json.Json

class FeedbackAuditEventSpec extends AnyFreeSpec with Matchers {

  "writes" - {

    "must include the userId when signed in" in {
      Json.toJson(FeedbackAuditEvent(Some("Int-1"), "CTUFS-inpage", "https://x/feedback/CTUFS-inpage")) mustBe Json.obj(
        "userId" -> "Int-1", "origin" -> "CTUFS-inpage", "feedbackUrl" -> "https://x/feedback/CTUFS-inpage"
      )
    }

    "must leave out a missing or blank userId" in {
      Json.toJson(FeedbackAuditEvent(None, "CTUFS-logout", "u")) mustBe Json.obj("origin" -> "CTUFS-logout", "feedbackUrl" -> "u")
      Json.toJson(FeedbackAuditEvent(Some(""), "CTUFS-logout", "u")) mustBe Json.obj("origin" -> "CTUFS-logout", "feedbackUrl" -> "u")
    }
  }

  "FeedbackOrigin" - {

    "must use the tags and link paths from the ticket" in {
      FeedbackOrigin.values.map(o => o.tag -> o.path).toSeq mustBe Seq(
        "CTUFS-challenge" -> "CTUFS-challenge",
        "CTUFS-inpage"    -> "CTUFS-inpage",
        "CTUFS-logout"    -> "CTUFS-logout",
        "CTUFS-padupdate" -> "CTUFS-propupdate"
      )
    }

    "must only resolve known tags" in {
      FeedbackOrigin.fromTag("CTUFS-padupdate") mustBe Some(FeedbackOrigin.PadUpdate)
      FeedbackOrigin.fromTag("https://evil.example") mustBe None
    }

    "must pick the origin from the journey" in {
      FeedbackOrigin.forJourney(models.Journey.Challenge) mustBe FeedbackOrigin.Challenge
      FeedbackOrigin.forJourney(models.Journey.Deletion) mustBe FeedbackOrigin.PadUpdate
    }
  }
}
