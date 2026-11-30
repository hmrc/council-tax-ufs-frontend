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

import play.api.libs.json.{Json, OWrites}

/**
 * Detail for the `UserLogin` explicit audit event, sent once per sign-in, on the first signed-in
 * page the user reaches after logging in with Government Gateway or One Login.
 * `loginMethod` comes from auth's identityProviderType: "GovernmentGateway" (SCP), "OneLogin" (ONE_LOGIN),
 * the value as received if it is neither, or "Unknown" when auth doesn't provide it.
 */
final case class UserLoginAuditEvent(
                                      userId: String,
                                      loginMethod: String
                                    )

object UserLoginAuditEvent {

  val AuditType: String = "UserLogin"

  implicit val writes: OWrites[UserLoginAuditEvent] = Json.writes[UserLoginAuditEvent]

  def loginMethod(identityProviderType: Option[String]): String =
    identityProviderType.map(_.trim).filter(_.nonEmpty) match {
      case Some(p) if p.equalsIgnoreCase("SCP")       => "GovernmentGateway"
      case Some(p) if p.equalsIgnoreCase("ONE_LOGIN") => "OneLogin"
      case Some(other)                                => other
      case None                                       => "Unknown"
    }
}