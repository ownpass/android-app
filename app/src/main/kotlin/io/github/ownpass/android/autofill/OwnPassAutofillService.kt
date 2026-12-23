@file:Suppress("DEPRECATION") // RemoteViews presentations are needed for Android 9 to 12.

package io.github.ownpass.android.autofill

import android.app.PendingIntent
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
import io.github.ownpass.android.R

/**
 * Hands out no credential data itself: it offers one "Fill with OwnPass" entry
 * that opens the app, where the person unlocks and picks.
 */
class OwnPassAutofillService : AutofillService() {

    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        val structure = request.fillContexts.last().structure
        if (structure.activityComponent.packageName == packageName) return callback.onSuccess(null)
        val form = readForm(structure) ?: return callback.onSuccess(null)
        val fillable = listOfNotNull(form.usernameId, form.passwordId)
        if (fillable.isEmpty() && form.savePasswordId == null) return callback.onSuccess(null)

        val response = FillResponse.Builder()
        if (fillable.isNotEmpty()) {
            // Mutable because Android adds its own extras to the intent.
            val pending = PendingIntent.getActivity(
                this, request.id, AutofillActivity.fillIntent(this, form),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_CANCEL_CURRENT,
            )
            val dataset = Dataset.Builder(RemoteViews(packageName, R.layout.autofill_item))
                .setAuthentication(pending.intentSender)
            fillable.forEach { dataset.setValue(it, null) }
            response.addDataset(dataset.build())
        }
        form.savePasswordId?.let { password ->
            val save = SaveInfo.Builder(SaveInfo.SAVE_DATA_TYPE_PASSWORD, arrayOf(password))
            form.usernameId?.let { save.setOptionalIds(arrayOf(it)) }
            response.setSaveInfo(save.build())
        }

        callback.onSuccess(response.build())
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        // The latest screen holds the values that were submitted. A name asked on an earlier one still counts.
        val forms = request.fillContexts.mapNotNull { readForm(it.structure) }
        val form = forms.lastOrNull { it.password.isNotEmpty() } ?: return callback.onSuccess()
        val username = form.username.ifEmpty {
            forms.lastOrNull { it.url == form.url && it.username.isNotEmpty() }?.username.orEmpty()
        }

        val pending = PendingIntent.getActivity(
            this, 0, AutofillActivity.saveIntent(this, form.url, username, form.password),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT,
        )
        callback.onSuccess(pending.intentSender)
    }
}
