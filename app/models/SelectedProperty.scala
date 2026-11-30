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

package models

import play.api.libs.json.{Json, OFormat}

/**
 * Details of the property the user is looking at, kept in the session so audit events can
 * report them later (for example LanguageToggle). Values the API did not provide are None.
 */
final case class SelectedProperty(
                                   propertyId: String,
                                   address: Option[String],
                                   postcode: Option[String],
                                   councilTaxBand: Option[String],
                                   country: Option[String],
                                   localAuthorityName: Option[String],
                                   localAuthorityReferenceNumber: Option[String],
                                   localAuthorityWebsite: Option[String],
                                   courtCode: Option[String],
                                   improvementIndicator: Option[String],
                                   mixedUse: Option[String],
                                   withEffectFrom: Option[String],
                                   propertyUrl: String
                                 )

object SelectedProperty {

  implicit val format: OFormat[SelectedProperty] = Json.format[SelectedProperty]

  // the property page shows placeholders when the API has no value; those are not real data.
  private val placeholders = Set("", "Not available", "Address not available")

  private def known(value: String): Option[String] = Option(value.trim).filterNot(placeholders.contains)

  // the API only gives the full address; a UK postcode at the end of it is taken as the postcode
  private val trailingPostcode = """(?i)([A-Z]{1,2}[0-9][A-Z0-9]?)\s*([0-9][A-Z]{2})\s*$""".r.unanchored

  def postcodeFrom(address: String): Option[String] =
    address match {
      case trailingPostcode(outward, inward) => Some(s"${outward.toUpperCase} ${inward.toUpperCase}")
      case _                                 => None
    }

  def from(viewModel: PropertyDetailViewModel, propertyUrl: String): SelectedProperty =
    SelectedProperty(
      propertyId                    = viewModel.propertyId,
      address                       = known(viewModel.address),
      postcode                      = known(viewModel.address).flatMap(postcodeFrom),
      councilTaxBand                = known(viewModel.band),
      country                       = known(viewModel.country),
      localAuthorityName            = known(viewModel.localCouncil),
      localAuthorityReferenceNumber = known(viewModel.councilRefNumber),
      localAuthorityWebsite         = viewModel.localCouncilLink.flatMap(known),
      courtCode                     = known(viewModel.courtCode),
      improvementIndicator          = known(viewModel.improvementInd),
      mixedUse                      = known(viewModel.mixedUse),
      withEffectFrom                = viewModel.effectiveFromIso,
      propertyUrl                   = propertyUrl
    )
}