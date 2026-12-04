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

import controllers.actions.{DataRetrievalAction, SessionIdentifierAction}
import models.SearchQuery
import play.api.i18n.I18nSupport
import play.api.i18n.Lang.logger
import play.api.mvc.*
import utils.PostcodeFormatter
import services.SearchResultsService
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import pages.AdvancedPropertySearchPage
import utils.{PaginationHelper, UrlEncryptor}
import views.html.{NoResultsReferenceView, NoResultsView, SearchResultsView}
import views.html.errors.ApiErrorView
import uk.gov.hmrc.play.http.HeaderCarrierConverter

import javax.inject.{Inject, Singleton}
import scala.concurrent.ExecutionContext

@Singleton
class SearchResultsController @Inject()(
                                         override val messagesApi: play.api.i18n.MessagesApi,
                                         sessionIdentify:          SessionIdentifierAction,
                                         urlEncryptor:             UrlEncryptor,
                                         getData:                  DataRetrievalAction,
                                         searchResultsService:     SearchResultsService,
                                         searchResultsView:        SearchResultsView,
                                         noResultsView:            NoResultsView,
                                         noResultsReferenceView:   NoResultsReferenceView,
                                         apiErrorView:             ApiErrorView,
                                         val controllerComponents: MessagesControllerComponents
                                       )(implicit ec: ExecutionContext)
  extends FrontendBaseController
    with I18nSupport {

  private def searchError(statusCode: Int, message: String)(implicit request: Request[_]): Result =
    InternalServerError(apiErrorView(models.ApiError(statusCode, message)))

  def show(postcode: String, page: Int): Action[AnyContent] =
    (sessionIdentify andThen getData).async { implicit request =>

      implicit val hc = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

      val searchPostcode = urlEncryptor.decrypt(postcode)
      val safePage = Math.max(1, page)
      val advancedAnswers = request.userAnswers.flatMap(_.get(AdvancedPropertySearchPage))

      val query = SearchQuery(
        postcode = searchPostcode,
        listType = "CVW,CVE",
        page = Some(safePage.toString),
        pageSize = Some("20"),
        propertyName = advancedAnswers.map(_.propertyNameOrNumber).filter(_.nonEmpty),
        street = advancedAnswers.map(_.street).filter(_.nonEmpty),
        town = advancedAnswers.map(_.townOrCity).filter(_.nonEmpty),
        councilTaxBand = advancedAnswers.map(_.councilTaxBand).filter(v => v.nonEmpty && v != "allBands"),
        bandStatus = advancedAnswers.map(_.bandStatus).filter(_.nonEmpty),
        localAuthority = advancedAnswers.map(_.localAuthority).filter(_.nonEmpty),
        localAuthorityReferenceNumber = advancedAnswers.map(_.localAuthorityReferenceNumber).filter(_.nonEmpty),
        courtCode = advancedAnswers.map(_.courtCode).filter(_.nonEmpty),
        propertyUse = advancedAnswers.map(_.propertyUse).filter(_.nonEmpty)
      )

      searchResultsService.search(query).map {

        case Left(error) =>
          error.statusCode match {
            case 404 =>
              Redirect(routes.SearchResultsController.noResults(postcode))
            case status =>
              logger.error(s"[SearchResultsController] API error status=$status")
              searchError(status, error.message)
          }

        case Right(None) =>
          Redirect(routes.SearchResultsController.noResults(postcode))

        case Right(Some(viewModel)) =>
          val cappedPage = Math.min(safePage, viewModel.totalPages)
          if (cappedPage != safePage) {
            Redirect(routes.SearchResultsController.show(postcode, cappedPage))
          } else {
            val pagination = PaginationHelper.buildPagination(
              currentPage  = viewModel.currentPage,
              totalPages   = viewModel.totalPages,
              buildPageUrl = p => routes.SearchResultsController.show(postcode, p).url
            )
            Ok(searchResultsView(viewModel, postcode, pagination))
          }
      }
    }

  // own URL so searches started from this page can be told apart from those started on the results page
  // an advanced search with a local authority reference number gets its own content, as the postcode may not be the problem
  def noResults(postcode: String): Action[AnyContent] =
    (sessionIdentify andThen getData) { implicit request =>
      val searchedByReference = request.userAnswers
        .flatMap(_.get(AdvancedPropertySearchPage))
        .exists(_.localAuthorityReferenceNumber.nonEmpty)

      if (searchedByReference) Ok(noResultsReferenceView())
      else Ok(noResultsView(PostcodeFormatter.format(urlEncryptor.decrypt(postcode))))
    }
}
