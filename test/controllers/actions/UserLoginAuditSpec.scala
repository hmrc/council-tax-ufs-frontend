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

package controllers.actions

import config.FrontendAppConfig
import models.audit.UserLoginAuditEvent
import models.requests.IdentifierRequest
import org.apache.pekko.stream.testkit.NoMaterializer
import org.mockito.ArgumentMatchers.{any, eq => eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatest.concurrent.ScalaFutures
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import org.scalatestplus.mockito.MockitoSugar
import play.api.mvc.{AnyContent, BodyParsers, Results}
import play.api.test.FakeRequest
import play.api.test.Helpers._
import services.{AuditService, UserAnswersMigrationService}
import uk.gov.hmrc.auth.core.{AuthConnector, InsufficientEnrolments}
import uk.gov.hmrc.auth.core.authorise.Predicate
import uk.gov.hmrc.auth.core.retrieve.Retrieval
import uk.gov.hmrc.auth.core.retrieve.v2.Retrievals
import uk.gov.hmrc.http.{HeaderCarrier, SessionKeys}

import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.{ExecutionContext, Future}

// runs without the application (no Mongo): every dependency of the action is a mock or a stub
class UserLoginAuditSpec extends AnyFreeSpec with Matchers with MockitoSugar with ScalaFutures {

  // answers the internalId retrieval, and the identityProviderType one with the given result
  private class SignedInAuthConnector(identityProvider: Future[Option[String]]) extends AuthConnector {
    override def authorise[A](predicate: Predicate, retrieval: Retrieval[A])
                             (implicit hc: HeaderCarrier, ec: ExecutionContext): Future[A] =
      if (retrieval == Retrievals.identityProviderType) identityProvider.map(_.asInstanceOf[A])
      else Future.successful(Some("Int-1").asInstanceOf[A])
  }

  private def action(audit: AuditService, identityProvider: Future[Option[String]] = Future.successful(Some("SCP"))) = {
    val migration = mock[UserAnswersMigrationService]
    when(migration.preLoginSessionIds(any())(any())).thenReturn(Nil)
    when(migration.migrate(any(), any())).thenReturn(Future.unit)
    new AuthenticatedIdentifierAction(new SignedInAuthConnector(identityProvider), mock[FrontendAppConfig], migration, audit,
      new BodyParsers.Default(stubPlayBodyParsers(NoMaterializer)))
  }

  private val ok = (_: IdentifierRequest[AnyContent]) => Future.successful(Results.Ok)

  "UserLogin audit" - {

    "must be sent on the first signed-in page after logging in, and remembered in the session" in {
      val audit  = mock[AuditService]
      val result = action(audit).invokeBlock(FakeRequest().withSession(SessionKeys.sessionId -> "session-new"), ok)

      session(result).get(LoginAudit.SessionKey) mustBe Some("session-new")
      verify(audit, org.mockito.Mockito.timeout(2000)).auditUserLogin(eqTo(UserLoginAuditEvent("Int-1", "GovernmentGateway")))(any())
    }

    "must not be sent again for the same sign-in" in {
      val audit   = mock[AuditService]
      val request = FakeRequest().withSession(SessionKeys.sessionId -> "session-new", LoginAudit.SessionKey -> "session-new")
      status(action(audit).invokeBlock(request, ok)) mustBe OK

      verify(audit, never()).auditUserLogin(any())(any())
    }

    "must be sent again after signing in again, which starts a new session" in {
      val audit   = mock[AuditService]
      val request = FakeRequest().withSession(SessionKeys.sessionId -> "session-2", LoginAudit.SessionKey -> "session-1")
      status(action(audit).invokeBlock(request, ok)) mustBe OK

      verify(audit, org.mockito.Mockito.timeout(2000)).auditUserLogin(any())(any())
    }

    "must record One Login sign-ins as OneLogin" in {
      val audit = mock[AuditService]
      status(action(audit, Future.successful(Some("ONE_LOGIN"))).invokeBlock(FakeRequest().withSession(SessionKeys.sessionId -> "s"), ok)) mustBe OK

      verify(audit, org.mockito.Mockito.timeout(2000)).auditUserLogin(eqTo(UserLoginAuditEvent("Int-1", "OneLogin")))(any())
    }

    "must still show the page, and record Unknown, when auth refuses the identityProviderType retrieval" in {
      val audit  = mock[AuditService]
      val result = action(audit, Future.failed(InsufficientEnrolments("403 Forbidden")))
        .invokeBlock(FakeRequest().withSession(SessionKeys.sessionId -> "s"), ok)

      status(result) mustBe OK
      verify(audit, org.mockito.Mockito.timeout(2000)).auditUserLogin(eqTo(UserLoginAuditEvent("Int-1", "Unknown")))(any())
    }
  }

  "UserLoginAuditEvent.loginMethod" - {

    "must name Government Gateway (SCP) and One Login (ONE_LOGIN), and pass anything else through" in {
      UserLoginAuditEvent.loginMethod(Some("SCP")) mustBe "GovernmentGateway"
      UserLoginAuditEvent.loginMethod(Some("ONE_LOGIN")) mustBe "OneLogin"
      UserLoginAuditEvent.loginMethod(Some("SOMETHING_NEW")) mustBe "SOMETHING_NEW"
      UserLoginAuditEvent.loginMethod(None) mustBe "Unknown"
    }
  }
}