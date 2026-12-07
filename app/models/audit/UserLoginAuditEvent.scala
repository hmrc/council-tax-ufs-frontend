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
 * `loginMethod` comes from auth's identityProviderType where the service is allowlisted for it, and
 * otherwise from credentials.providerType, which every service may retrieve. Both are normalised to
 * "GovernmentGateway" or "OneLogin"; anything else is recorded as received, and "Unknown" when auth
 * gives neither.
 */
final case class UserLoginAuditEvent(
                                      userId: String,
                                      loginMethod: String
                                    )

object UserLoginAuditEvent {

  val AuditType: String = "UserLogin"

  implicit val writes: OWrites[UserLoginAuditEvent] = Json.writes[UserLoginAuditEvent]

  /**
   * Normalises what auth calls the provider. identityProviderType gives "SCP" or "ONE_LOGIN";
   * credentials.providerType gives "GovernmentGateway" or "one-login" for the same two sign-ins.
   */
  def loginMethod(provider: Option[String]): String =
    provider.map(_.trim).filter(_.nonEmpty) match {
      case Some(p) if p.equalsIgnoreCase("SCP") || p.equalsIgnoreCase("GovernmentGateway")  => "GovernmentGateway"
      case Some(p) if p.equalsIgnoreCase("ONE_LOGIN") || p.equalsIgnoreCase("one-login")    => "OneLogin"
      case Some(other)                                                                      => other
      case None                                                                             => "Unknown"
    }
}