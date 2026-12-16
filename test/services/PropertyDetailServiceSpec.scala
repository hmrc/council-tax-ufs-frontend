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

import base.SpecBase
import connectors.BridgeIntegrationConnector
import models.{HistoricBandEntry, HistoricBandsViewModel, LatestListEntry, PropertyDetailResponse}
import org.mockito.ArgumentMatchers.{any, eq => eqTo}
import org.mockito.Mockito.when
import org.scalatestplus.mockito.MockitoSugar
import play.api.i18n.Lang
import play.api.libs.json.Json
import uk.gov.hmrc.http.HeaderCarrier

import scala.concurrent.{ExecutionContext, Future}

class PropertyDetailServiceSpec extends SpecBase with MockitoSugar {

  implicit private val ec: ExecutionContext = ExecutionContext.global

  "PropertyDetailService.getHistoricBands" - {

    "must return completed API band periods and omit the current period" in {
      val connector = mock[BridgeIntegrationConnector]
      val response = Json.parse(
        """
          |{
          |  "results": {
          |    "records": [
          |      {
          |        "data": {
          |          "list": {
          |            "id": {"value": "1993"},
          |            "country": {"code": "E92000001"},
          |            "collection_authority": {"code": "Cardiff Council"}
          |          },
          |          "list_entry": {
          |            "valuation": {"value": "B"},
          |            "period": {"effective_from_date": "1993-04-01", "effective_to_date": "2000-01-01"},
          |            "addresses": {"full": "1 Test Street"},
          |            "administration": {"judicially_ordered_by": "R"},
          |            "property": {"collection_authority_ref": "REF-123", "workflow": {"improvement_ind": "N"}},
          |            "use": {"composite_ind": "C"}
          |          }
          |        }
          |      },
          |      {
          |        "data": {
          |          "list": {},
          |          "list_entry": {
          |            "valuation": {"value": "C"},
          |            "period": {"effective_from_date": "2000-01-01"},
          |            "addresses": {"full": "1 Test Street"}
          |          }
          |        }
          |      }
          |    ]
          |  }
          |}
          |""".stripMargin
      ).as[PropertyDetailResponse]

      when(connector.propertyDetail(eqTo("PROP-123"))(any[HeaderCarrier]))
        .thenReturn(Future.successful(Right(response)))

      val result = new PropertyDetailService(connector)
        .getHistoricBands("PROP-123")(HeaderCarrier(), Lang("en")).futureValue

      result mustBe Right(
        Some(
          HistoricBandsViewModel(
            "PROP-123",
            "1 Test Street",
            Seq(
              HistoricBandEntry(
                band = "B",
                effectiveFromDate = "1 April 1993",
                effectiveToDate = "1 January 2000",
                localAuthority = "Cardiff Council",
                councilRefNumber = "REF-123",
                improvementInd = "No",
                mixedUse = "Yes",
                courtCode = "R",
                valuationList = "1993"
              )
            )
          )
        )
      )
    }
  }

  "PropertyDetailService.compositeToYesNo" - {
    "must show mixed use for a composite property (C) and not for domestic use only (N)" in {
      PropertyDetailService.compositeToYesNo("C") mustBe "Yes"
      PropertyDetailService.compositeToYesNo("c ") mustBe "Yes"
      PropertyDetailService.compositeToYesNo("N") mustBe "No"
    }

    "must not guess for any other value" in {
      PropertyDetailService.compositeToYesNo("X") mustBe "Not available"
      PropertyDetailService.compositeToYesNo("") mustBe "Not available"
    }
  }

  "PropertyDetailService.getPropertyDetail" - {
    "must use the country label and Welsh date when the country code is shared" in {
      val connector = mock[BridgeIntegrationConnector]
      val response = Json.parse(
        """
          |{
          |  "results": {
          |    "records": [{
          |      "data": {
          |        "list": {
          |          "country": { "code": "W92000004", "label": "England" },
          |          "collection_authority": { "code": "TEST" }
          |        },
          |        "list_entry": {
          |          "valuation": { "value": "C" },
          |          "period": { "effective_from_date": "2024-01-01" },
          |          "administration": {
          |            "judicially_ordered_by": "R",
          |            "collection_authority_ref": "WRONG-REF"
          |          },
          |          "property": {
          |            "id": { "value": "PROP-123" },
          |            "collection_authority_ref": "273996000001",
          |            "address": { "full": "1 Test Street" },
          |            "workflow": { "improvement_ind": "N" }
          |          },
          |          "use": { "composite_ind": "N" }
          |        }
          |      }
          |    }]
          |  }
          |}
          |""".stripMargin
      ).as[PropertyDetailResponse]

      when(connector.propertyDetail(eqTo("PROP-123"))(any[HeaderCarrier]))
        .thenReturn(Future.successful(Right(response)))

      val result = new PropertyDetailService(connector)
        .getPropertyDetail("PROP-123")(HeaderCarrier(), Lang("cy")).futureValue

      result.toOption.flatten.map(_.country) mustBe Some("England")
      result.toOption.flatten.map(_.effectiveFromDate) mustBe Some("1 Ionawr 2024")
      result.toOption.flatten.map(_.councilRefNumber) mustBe Some("273996000001")
      result.toOption.flatten.map(_.courtCode) mustBe Some("R")
    }

    "must show the council label and an absolute link for a scheme-less pointer" in {
      val connector = mock[BridgeIntegrationConnector]
      val response = Json.parse(
        """
          |{
          |  "results": {
          |    "records": [{
          |      "data": {
          |        "list": {
          |          "collection_authority": {
          |            "code": "W07000064", "label": "Manchester", "pointer": "www.manchester.gov.uk"
          |          }
          |        },
          |        "list_entry": {
          |          "valuation": { "value": "C" },
          |          "period": { "effective_from_date": "2024-01-01" },
          |          "property": { "id": { "value": "PROP-123" }, "address": { "full": "1 Test Street" } }
          |        }
          |      }
          |    }]
          |  }
          |}
          |""".stripMargin
      ).as[PropertyDetailResponse]

      when(connector.propertyDetail(eqTo("PROP-123"))(any[HeaderCarrier]))
        .thenReturn(Future.successful(Right(response)))

      val model = new PropertyDetailService(connector)
        .getPropertyDetail("PROP-123")(HeaderCarrier(), Lang("en")).futureValue.toOption.flatten.value

      model.localCouncil mustBe "Manchester"
      model.localCouncilCode mustBe "W07000064"
      model.localCouncilLink mustBe Some("https://www.manchester.gov.uk")
    }
  }

  "PropertyDetailService.getLatestListEntry" - {

    def record(id: String, from: String, to: Option[String]): String = {
      val toJson = to.fold("")(t => s""", "effective_to_date": $t""")
      s"""{"data": {"list": {"class": {"code": "CVE"}}, "list_entry": {"id": {"value": "$id"},
         |  "period": {"effective_from_date": "$from"$toJson}}}}""".stripMargin
    }

    def latestFor(records: String*) = {
      val connector = mock[BridgeIntegrationConnector]
      val response  = Json.parse(s"""{"results": {"records": [${records.mkString(",")}]}}""").as[PropertyDetailResponse]
      when(connector.propertyDetail(eqTo("PROP-1"))(any[HeaderCarrier])).thenReturn(Future.successful(Right(response)))
      new PropertyDetailService(connector).getLatestListEntry("PROP-1")(HeaderCarrier()).futureValue
    }

    Seq(
      "missing"           -> None,
      "JSON null"         -> Some("null"),
      "the string null"   -> Some("\"null\""),
      "the string None"   -> Some("\"None\""),
      "the string NULL"   -> Some("\"NULL\""),
      "an empty string"   -> Some("\"\""),
      "blank"             -> Some("\"  \"")
    ).foreach { case (label, to) =>
      s"must pick the record whose effective_to_date is $label, even when a closed record has a later from date" in {
        latestFor(
          record("CLOSED", "2024-01-01", Some("\"2025-01-01\"")),
          record("OPEN", "2000-01-01", to)
        ) mustBe Right(LatestListEntry("OPEN", "CVE"))
      }
    }

    "must fail when every record has an effective_to_date" in {
      latestFor(record("CLOSED", "2024-01-01", Some("\"2025-01-01\""))).isLeft mustBe true
    }
  }
}