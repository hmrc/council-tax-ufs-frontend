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

import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import play.api.libs.json.Json

class UserLoginAuditEventSpec extends AnyFreeSpec with Matchers {

  "loginMethod" - {

    "must report Government Gateway from either retrieval auth answers with" in {
      // identityProviderType says SCP; credentials.providerType says GovernmentGateway
      UserLoginAuditEvent.loginMethod(Some("SCP")) mustBe "GovernmentGateway"
      UserLoginAuditEvent.loginMethod(Some("GovernmentGateway")) mustBe "GovernmentGateway"
    }

    "must report One Login from either retrieval auth answers with" in {
      UserLoginAuditEvent.loginMethod(Some("ONE_LOGIN")) mustBe "OneLogin"
      UserLoginAuditEvent.loginMethod(Some("one-login")) mustBe "OneLogin"
    }

    "must ignore the case and surrounding space auth uses" in {
      UserLoginAuditEvent.loginMethod(Some("  governmentgateway  ")) mustBe "GovernmentGateway"
    }

    "must record an unrecognised provider as it was received, so it is visible in Splunk" in {
      UserLoginAuditEvent.loginMethod(Some("PrivilegedApplication")) mustBe "PrivilegedApplication"
    }

    "must record Unknown when auth provides nothing" in {
      UserLoginAuditEvent.loginMethod(None) mustBe "Unknown"
      UserLoginAuditEvent.loginMethod(Some("   ")) mustBe "Unknown"
    }
  }

  "writes" - {

    "must send the user id and the login method" in {
      Json.toJsObject(UserLoginAuditEvent("Int-1", "GovernmentGateway")) mustBe
        Json.obj("userId" -> "Int-1", "loginMethod" -> "GovernmentGateway")
    }
  }
}
