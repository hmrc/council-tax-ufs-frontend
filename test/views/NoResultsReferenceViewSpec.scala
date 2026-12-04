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

package views

import base.SpecBase
import org.jsoup.Jsoup
import play.api.mvc.AnyContentAsEmpty
import play.api.test.FakeRequest
import views.html.NoResultsReferenceView

class NoResultsReferenceViewSpec extends SpecBase {

  private val application = applicationBuilder(userAnswers = None).build()
  private val view        = application.injector.instanceOf[NoResultsReferenceView]
  private val msgs        = messages(application)

  implicit private val fakeRequest: FakeRequest[AnyContentAsEmpty.type] = FakeRequest()

  private lazy val doc = Jsoup.parse(view()(fakeRequest, msgs).toString)

  "NoResultsReferenceView" - {

    "must render the title and heading" in {
      doc.title() must include(msgs("noResultsReference.title"))
      doc.select("h1.govuk-heading-xl").text() mustBe msgs("noResultsReference.heading")
    }

    "must render the check and contact council paragraphs" in {
      val paragraphs = doc.select("main p.govuk-body")
      paragraphs.get(0).text() mustBe msgs("noResultsReference.check")
      paragraphs.get(1).text() mustBe msgs("noResultsReference.contactCouncil")
    }

    "must not render the postcode search again form" in {
      doc.select("input#value").size() mustBe 0
    }
  }
}
