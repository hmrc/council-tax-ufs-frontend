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

import models.{PropertyDetailViewModel, SelectedProperty}
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import play.api.libs.json.Json

class LanguageToggleAuditEventSpec extends AnyFreeSpec with Matchers {

  private val viewModel = PropertyDetailViewModel(
    propertyId        = "127f4202",
    address           = "23, Cheetham, Manchester, M4 4AY",
    band              = "E",
    effectiveFromDate = "1 April 2005",
    localCouncil      = "Manchester",
    localCouncilCode  = "E08000003",
    localCouncilLink  = Some("https://www.manchester.gov.uk"),
    councilRefNumber  = "Not available",
    improvementInd    = "No",
    mixedUse          = "No",
    courtCode         = "None",
    country           = "England",
    effectiveFromIso  = Some("2005-04-01")
  )

  "SelectedProperty.from" - {

    "must keep real values and drop the placeholders the property page shows" in {
      SelectedProperty.from(viewModel, "/council-tax-ufs/property/127f4202") mustBe SelectedProperty(
        propertyId                    = "127f4202",
        address                       = Some("23, Cheetham, Manchester, M4 4AY"),
        postcode                      = Some("M4 4AY"),
        councilTaxBand                = Some("E"),
        country                       = Some("England"),
        localAuthorityName            = Some("Manchester"),
        localAuthorityReferenceNumber = None,
        localAuthorityWebsite         = Some("https://www.manchester.gov.uk"),
        courtCode                     = Some("None"),
        improvementIndicator          = Some("No"),
        mixedUse                      = Some("No"),
        withEffectFrom                = Some("2005-04-01"),
        propertyUrl                   = "/council-tax-ufs/property/127f4202"
      )
    }
  }

  "postcodeFrom" - {

    "must take the postcode from the end of the full address, in standard form" in {
      SelectedProperty.postcodeFrom("23, Cheetham, Manchester, M4 4AY") mustBe Some("M4 4AY")
      SelectedProperty.postcodeFrom("1 High Street, London, sw1a1aa") mustBe Some("SW1A 1AA")
      SelectedProperty.postcodeFrom("Flat 2, 10 Road, Cardiff, CF14 1AA ") mustBe Some("CF14 1AA")
    }

    "must not guess when the address does not end with a postcode" in {
      SelectedProperty.postcodeFrom("23, Cheetham, Manchester") mustBe None
      SelectedProperty.postcodeFrom("Unit M4 4AY Business Park, Leeds") mustBe None
    }

    "must leave the postcode out when the address is not available" in {
      SelectedProperty.from(viewModel.copy(address = "Address not available"), "/p").postcode mustBe None
    }
  }

  "writes" - {

    "must always include the page and language, and leave out what is not known" in {
      Json.toJson(LanguageToggleAuditEvent(None, "/council-tax-ufs/postcode-search", "cy", None, None)) mustBe Json.obj(
        "pageUrl"          -> "/council-tax-ufs/postcode-search",
        "languageSelected" -> "cy"
      )
    }

    "must include the user and the property fields, flat in the detail, when they are known" in {
      val property = SelectedProperty.from(viewModel, "/council-tax-ufs/property/127f4202")
      val json     = Json.toJson(LanguageToggleAuditEvent(Some("Int-1"), "/council-tax-ufs/property/127f4202", "en", Some("M4 4A"), Some(property)))

      (json \ "userId").as[String] mustBe "Int-1"
      (json \ "searchedPostcode").as[String] mustBe "M4 4A"
      (json \ "languageSelected").as[String] mustBe "en"
      (json \ "address").as[String] mustBe "23, Cheetham, Manchester, M4 4AY"
      (json \ "postcode").as[String] mustBe "M4 4AY"
      (json \ "councilTaxBand").as[String] mustBe "E"
      (json \ "localAuthorityName").as[String] mustBe "Manchester"
      (json \ "propertyUrl").as[String] mustBe "/council-tax-ufs/property/127f4202"
      (json \ "courtCode").as[String] mustBe "None"
      (json \ "withEffectFrom").as[String] mustBe "2005-04-01"
      (json \ "localAuthorityReferenceNumber").toOption mustBe None
      (json \ "property").toOption mustBe None
    }
  }
}