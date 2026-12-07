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

package controllers

import base.SpecBase
import models.SelectedProperty
import models.audit.LanguageToggleAuditEvent
import org.mockito.ArgumentMatchers.{any, eq => eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.{AdvancedPropertySearchPage, PostcodeSearchPage, SelectedPropertyPage}
import play.api.i18n.Lang
import play.api.inject.bind
import repositories.SessionRepository
import services.AuditService
import uk.gov.hmrc.http.SessionKeys

import scala.concurrent.Future
import play.api.test.FakeRequest
import play.api.test.Helpers.*

class LanguageSwitchControllerSpec extends SpecBase with MockitoSugar {

  "LanguageSwitchController" - {

    "must be the controller behind the English / Cymraeg links in the page header, so toggling is audited" in {
      val application = applicationBuilder().build()

      running(application) {
        val html = contentAsString(route(application, FakeRequest(GET, routes.PostcodeSearchController.onPageLoad(models.NormalMode).url)).value)
        // the header links come from play-frontend-hmrc, which points them at /hmrc-frontend/language/:lang
        html must include(routes.LanguageSwitchController.switchToLanguage("cy").url)
      }
    }

    "must fall back to the index page" in {
      val application = applicationBuilder().build()

      running(application) {
        val controller = application.injector.instanceOf[LanguageSwitchController]
        controller.fallbackURL mustEqual routes.IndexController.onPageLoad().url
      }
    }

    "must expose the English and Welsh languages" in {
      val application = applicationBuilder().build()

      running(application) {
        val controller = application.injector.instanceOf[LanguageSwitchController]
        controller.languageMap mustEqual Map("en" -> Lang("en"), "cy" -> Lang("cy"))
      }
    }

    "must redirect to the referer and set the Welsh language cookie when switching to cy" in {
      val application = applicationBuilder().build()

      running(application) {
        val request = FakeRequest(GET, routes.LanguageSwitchController.switchToLanguage("cy").url)
          .withHeaders("Referer" -> "/council-tax-ufs/somewhere")

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual "/council-tax-ufs/somewhere"
        cookies(result).get("PLAY_LANG").map(_.value) mustBe Some("cy")
      }
    }

    "must send a LanguageToggle audit event with the page, language, user and selected property" in {
      val property = SelectedProperty("127f4202", Some("23, Cheetham, Manchester, M4 4AY"), Some("M4 4AY"), Some("E"), Some("England"),
        Some("Manchester"), None, None, None, Some("No"), Some("No"), Some("2005-04-01"), "/council-tax-ufs/property/127f4202")
      val answers  = emptyUserAnswers
        .set(PostcodeSearchPage, " m4 4ay ").success.value
        .set(SelectedPropertyPage, property).success.value

      val repository = mock[SessionRepository]
      val audit      = mock[AuditService]
      when(repository.get(any())).thenReturn(Future.successful(Some(answers)))

      val application = applicationBuilder()
        .overrides(bind[SessionRepository].toInstance(repository), bind[AuditService].toInstance(audit))
        .build()

      running(application) {
        val request = FakeRequest(GET, routes.LanguageSwitchController.switchToLanguage("cy").url)
          .withHeaders("Referer" -> "https://www.qa.tax.service.gov.uk/council-tax-ufs/property/127f4202?x=1")
          .withSession(SessionKeys.sessionId -> "session-1")
        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        verify(audit, org.mockito.Mockito.timeout(2000)).auditLanguageToggle(eqTo(LanguageToggleAuditEvent(
          Some(""), "/council-tax-ufs/property/127f4202", "cy", Some("M4 4AY"), Some(property))))(any())
      }
    }

    "must report the full metrics on every toggle, including when the answers are still under the pre-login session id" in {
      val property = SelectedProperty("127f4202", Some("23, Cheetham, Manchester, M4 4AY"), Some("M4 4AY"), Some("E"), Some("England"),
        Some("Manchester"), None, None, None, Some("No"), Some("No"), Some("2005-04-01"), "/council-tax-ufs/property/127f4202")
      val answers  = emptyUserAnswers
        .set(PostcodeSearchPage, "M4 4AY").success.value
        .set(SelectedPropertyPage, property).success.value

      val repository = mock[SessionRepository]
      val audit      = mock[AuditService]
      val authConnector = mock[uk.gov.hmrc.auth.core.AuthConnector]

      // signed in, so the toggle resolves the internalId, but the property is only on the session record
      when(authConnector.authorise[Option[String]](any(), any())(any(), any())).thenReturn(Future.successful(Some("Int-1")))
      when(repository.get(eqTo("Int-1"))).thenReturn(Future.successful(None))
      when(repository.get(eqTo("session-1"))).thenReturn(Future.successful(Some(answers)))
      when(repository.set(any())).thenReturn(Future.successful(true))
      when(repository.clear(any())).thenReturn(Future.successful(true))

      val application = applicationBuilder()
        .overrides(
          bind[SessionRepository].toInstance(repository),
          bind[AuditService].toInstance(audit),
          bind[uk.gov.hmrc.auth.core.AuthConnector].toInstance(authConnector)
        ).build()

      running(application) {
        val request = FakeRequest(GET, routes.LanguageSwitchController.switchToLanguage("cy").url)
          .withHeaders("Referer" -> "/council-tax-ufs/property/127f4202")
          .withSession(SessionKeys.sessionId -> "session-1", SessionKeys.authToken -> "Bearer token")
        status(route(application, request).value) mustEqual SEE_OTHER

        verify(audit, org.mockito.Mockito.timeout(2000)).auditLanguageToggle(eqTo(LanguageToggleAuditEvent(
          Some("Int-1"), "/council-tax-ufs/property/127f4202", "cy", Some("M4 4AY"), Some(property))))(any())
      }
    }

    "must still switch language, and audit just the page and language, when nothing has been answered yet" in {
      val audit = mock[AuditService]
      val application = applicationBuilder().overrides(bind[AuditService].toInstance(audit)).build()

      running(application) {
        val request = FakeRequest(GET, routes.LanguageSwitchController.switchToLanguage("en").url)
          .withHeaders("Referer" -> "/council-tax-ufs/postcode-search")
        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual "/council-tax-ufs/postcode-search"
        // not signed in, so the mdtp sessionId is not a user id: sent blank, as for PropertySearch
        val captor = org.mockito.ArgumentCaptor.forClass(classOf[LanguageToggleAuditEvent])
        verify(audit, org.mockito.Mockito.timeout(2000)).auditLanguageToggle(captor.capture())(any())
        captor.getValue.userId mustBe Some("")
        captor.getValue.copy(userId = None) mustBe LanguageToggleAuditEvent(None, "/council-tax-ufs/postcode-search", "en", None, None)
      }
    }

    "must record the postcode from an advanced search when that was the latest search" in {
      val advanced = models.AdvancedPropertySearch("", "", "", "cf14", "", "", "", "", "", "")
      val answers  = emptyUserAnswers.set(AdvancedPropertySearchPage, advanced).success.value

      val repository = mock[SessionRepository]
      val audit      = mock[AuditService]
      when(repository.get(any())).thenReturn(Future.successful(Some(answers)))

      val application = applicationBuilder()
        .overrides(bind[SessionRepository].toInstance(repository), bind[AuditService].toInstance(audit))
        .build()

      running(application) {
        val request = FakeRequest(GET, routes.LanguageSwitchController.switchToLanguage("cy").url)
          .withHeaders("Referer" -> "/council-tax-ufs/search-results")
          .withSession(SessionKeys.sessionId -> "session-1")
        status(route(application, request).value) mustEqual SEE_OTHER

        verify(audit, org.mockito.Mockito.timeout(2000)).auditLanguageToggle(eqTo(LanguageToggleAuditEvent(
          Some(""), "/council-tax-ufs/search-results", "cy", Some("CF14"), None)))(any())
      }
    }

    "must redirect to the fallback URL when there is no referer" in {
      val application = applicationBuilder().build()

      running(application) {
        val result = route(application, FakeRequest(GET, routes.LanguageSwitchController.switchToLanguage("en").url)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.IndexController.onPageLoad().url
      }
    }
  }
}