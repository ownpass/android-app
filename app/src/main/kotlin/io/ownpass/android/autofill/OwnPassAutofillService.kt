@file:Suppress("DEPRECATION") // RemoteViews presentations are needed for Android 9 to 12.

package io.ownpass.android.autofill

import android.app.PendingIntent
import android.content.Intent
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.widget.RemoteViews
import io.ownpass.android.R

/**
 * Hands out no credential data itself: it offers one "Fill with OwnPass" entry
 * that opens the app, where the user unlocks and picks.
 */
class OwnPassAutofillService : AutofillService() {

    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        val form = FormParser.parse(request.fillContexts.last().structure)
        if (form == null || form.url.endsWith("://$packageName")) return callback.onSuccess(null)

        val presentation = RemoteViews(packageName, R.layout.autofill_item)
        val intent = AutofillActivity.fillIntent(this, form)
        // Mutable because Android adds its own extras to the intent.
        val pending = PendingIntent.getActivity(
            this, request.id, intent,
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_CANCEL_CURRENT,
        )
        val dataset = Dataset.Builder(presentation).setAuthentication(pending.intentSender)
        listOfNotNull(form.usernameId, form.passwordId).forEach { dataset.setValue(it, null) }

        val save = SaveInfo.Builder(SaveInfo.SAVE_DATA_TYPE_PASSWORD, arrayOf(form.passwordId))
        form.usernameId?.let { save.setOptionalIds(arrayOf(it)) }

        callback.onSuccess(
            FillResponse.Builder().addDataset(dataset.build()).setSaveInfo(save.build()).build(),
        )
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        // The latest screen holds the values that were submitted.
        val forms = request.fillContexts.mapNotNull { FormParser.parse(it.structure) }
        val form = forms.lastOrNull { it.password.isNotEmpty() } ?: return callback.onSuccess()
        val username = form.username.ifEmpty { forms.lastOrNull { it.username.isNotEmpty() }?.username.orEmpty() }

        val intent = AutofillActivity.saveIntent(this, form.url, username, form.password)
        val pending = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT,
        )
        callback.onSuccess(pending.intentSender)
    }
}
