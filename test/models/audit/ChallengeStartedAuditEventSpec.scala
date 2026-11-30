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

import models.SelectedProperty
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import play.api.libs.json.Json
import utils.DateTimeFormats

class ChallengeStartedAuditEventSpec extends AnyFreeSpec with Matchers {

  private val property = SelectedProperty(
    propertyId                    = "13090368000",
    address                       = Some("6 STAYNOR LINK, SELBY, YO8 8GE"),
    postcode                      = Some("YO8 8GE"),
    councilTaxBand                = Some("C"),
    country                       = Some("England"),
    localAuthorityName            = Some("Selby"),
    localAuthorityReferenceNumber = Some("2800680527300069"),
    localAuthorityWebsite         = Some("http://www.selby.gov.uk"),
    courtCode                     = Some("None"),
    improvementIndicator          = Some("No"),
    mixedUse                      = Some("No"),
    withEffectFrom                = Some("2020-12-29"),
    propertyUrl                   = "/council-tax-ufs/property/13090368000"
  )

  "writes" - {

    "must match the shape of the live service's ChallengeStarted event: property fields flat in the detail" in {
      Json.toJson(ChallengeStartedAuditEvent("Int-1", Some(property))) mustBe Json.obj(
        "userId"                        -> "Int-1",
        "propertyId"                    -> "13090368000",
        "address"                       -> "6 STAYNOR LINK, SELBY, YO8 8GE",
        "postcode"                      -> "YO8 8GE",
        "councilTaxBand"                -> "C",
        "country"                       -> "England",
        "localAuthorityName"            -> "Selby",
        "localAuthorityReferenceNumber" -> "2800680527300069",
        "localAuthorityWebsite"         -> "http://www.selby.gov.uk",
        "courtCode"                     -> "None",
        "improvementIndicator"          -> "No",
        "mixedUse"                      -> "No",
        "withEffectFrom"                -> "2020-12-29",
        "propertyUrl"                   -> "/council-tax-ufs/property/13090368000"
      )
    }

    "must send just the user when no property is in the session" in {
      Json.toJson(ChallengeStartedAuditEvent("session-1", None)) mustBe Json.obj("userId" -> "session-1")
    }
  }

  "DateTimeFormats.isoDate" - {

    "must give the API date as yyyy-MM-dd, from either API format" in {
      DateTimeFormats.isoDate("2020-12-29T00:00:00Z") mustBe Some("2020-12-29")
      DateTimeFormats.isoDate("20201229") mustBe Some("2020-12-29")
      DateTimeFormats.isoDate("not a date") mustBe None
    }
  }
}