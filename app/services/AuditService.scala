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

package services

import models.audit.{ChallengeStartedAuditEvent, FeedbackAuditEvent, FormSubmissionAuditEvent, LanguageToggleAuditEvent, PropertySearchAuditEvent, UserLoginAuditEvent}
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.audit.http.connector.AuditConnector

import javax.inject.{Inject, Singleton}
import scala.concurrent.ExecutionContext

/**
 * Explicit audit events for CIP / Splunk. Sending is fire-and-forget: a datastream failure is
 * logged by play-auditing and never affects the user's journey. Add one method per event type.
 */
@Singleton
class AuditService @Inject()(auditConnector: AuditConnector)(implicit ec: ExecutionContext) {

  def auditPropertySearch(event: PropertySearchAuditEvent)(implicit hc: HeaderCarrier): Unit =
    auditConnector.sendExplicitAudit(PropertySearchAuditEvent.AuditType, event)

  def auditLanguageToggle(event: LanguageToggleAuditEvent)(implicit hc: HeaderCarrier): Unit =
    auditConnector.sendExplicitAudit(LanguageToggleAuditEvent.AuditType, event)

  def auditUserLogin(event: UserLoginAuditEvent)(implicit hc: HeaderCarrier): Unit =
    auditConnector.sendExplicitAudit(UserLoginAuditEvent.AuditType, event)

  def auditChallengeStarted(event: ChallengeStartedAuditEvent)(implicit hc: HeaderCarrier): Unit =
    auditConnector.sendExplicitAudit(ChallengeStartedAuditEvent.AuditType, event)

  def auditFeedback(event: FeedbackAuditEvent)(implicit hc: HeaderCarrier): Unit =
    auditConnector.sendExplicitAudit(FeedbackAuditEvent.AuditType, event)

  def auditFormSubmission(event: FormSubmissionAuditEvent)(implicit hc: HeaderCarrier): Unit =
    auditConnector.sendExplicitAudit(FormSubmissionAuditEvent.AuditType, event)
}
