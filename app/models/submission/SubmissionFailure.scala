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

/**
 * Why a submission did not go through, as reported in the `FormSubmission` audit event's
 * `failureCategory` and `failureReason`. The reference is kept so a failed attempt is still
 * reported against the challenge id the user would have been given.
 */
final case class SubmissionFailure(reference: String, category: String, reason: String)

object SubmissionFailure {

  /** The answers do not make up a submission, so nothing was sent. */
  val Validation: String = "validation"

  /** The request was sent but bridge-integration rejected it or could not be reached. */
  val Downstream: String = "downstream"

  /** Anything unexpected, including an exception on our side. */
  val Technical: String = "technical"

  val categories: Set[String] = Set(Validation, Downstream, Technical)
}
