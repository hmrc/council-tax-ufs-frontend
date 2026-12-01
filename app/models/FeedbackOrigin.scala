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

package models

/**
 * Where a user came from when going to the HMRC feedback service. `tag` is the origin tag recorded in the
 * audit event; `path` is the last segment of the feedback link, https://www.tax.service.gov.uk/feedback/<path>.
 * Padupdate's link path is propupdate while its tag is padupdate, as written in the ticket's table.
 */
enum FeedbackOrigin(val tag: String, val path: String) {
  case Challenge extends FeedbackOrigin("CTUFS-challenge", "CTUFS-challenge")
  case InPage    extends FeedbackOrigin("CTUFS-inpage", "CTUFS-inpage")
  case Logout    extends FeedbackOrigin("CTUFS-logout", "CTUFS-logout")
  case PadUpdate extends FeedbackOrigin("CTUFS-padupdate", "CTUFS-propupdate")
}

object FeedbackOrigin {

  def fromTag(tag: String): Option[FeedbackOrigin] = values.find(_.tag == tag)

  // the feedback shown after a request is sent depends on the journey it was sent from
  def forJourney(journey: Journey): FeedbackOrigin = journey match {
    case Journey.Challenge => Challenge
    case Journey.Deletion  => PadUpdate
  }
}
