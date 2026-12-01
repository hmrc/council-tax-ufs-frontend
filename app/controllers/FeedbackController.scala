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

import config.FrontendAppConfig
import controllers.actions.SessionIdentifierAction
import models.FeedbackOrigin
import models.audit.{FeedbackAuditEvent, PropertySearchAuditEvent}
import play.api.Logging
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import services.AuditService
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.play.http.HeaderCarrierConverter

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

class FeedbackController @Inject()(
                                    val controllerComponents: MessagesControllerComponents,
                                    config: FrontendAppConfig,
                                    sessionIdentify: SessionIdentifierAction,
                                    auditService: AuditService
                                  )(implicit ec: ExecutionContext) extends FrontendBaseController with Logging {

  // the feedback link in the header: audits CTUFS-inpage, then sends the user to the feedback service
  def inPage(): Action[AnyContent] = Action.async { implicit request =>
    val hc = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

    sessionIdentify.resolveUserId(request)
      .map(_.map(PropertySearchAuditEvent.auditUserId).filter(_.nonEmpty))
      .recover { case NonFatal(ex) =>
        logger.warn(s"[FeedbackController] userId not resolved for feedback audit: ${ex.getClass.getSimpleName}")
        None
      }
      .map { userId =>
        val url = config.feedbackUrl(FeedbackOrigin.InPage)
        auditService.auditFeedback(FeedbackAuditEvent(userId, FeedbackOrigin.InPage.tag, url))(hc)
        Redirect(url)
      }
  }
}
