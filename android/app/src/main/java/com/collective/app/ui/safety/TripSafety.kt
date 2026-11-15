package com.collective.app.ui.safety

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.collective.app.R
import com.collective.app.data.model.LatLng
import com.collective.app.data.repository.EmergencyContact
import com.collective.app.util.PhoneCheck
import com.collective.app.util.SaPhoneNumbers

private const val TAG = "TripSafety"

/** What safety features need to know about a ride, already turned into display text. */
data class TripDetails(
    val route: String,
    val schedule: String,
    /** The other person: the driver if you're the passenger, the passenger if you're driving. */
    val otherPersonName: String,
    val otherPersonPhone: String?,
    val iAmDriver: Boolean,
    /** "White VW Polo · CA 123-456" for a verified driver, so whoever gets the message knows the car. */
    val vehicle: String? = null,
)

private fun displayPhone(e164: String?): String? =
    e164?.let { (SaPhoneNumbers.check(it) as? PhoneCheck.Valid)?.national ?: it }

private fun mapsLink(location: LatLng?): String? =
    location?.let { "https://maps.google.com/?q=${it.latitude},${it.longitude}" }

/**
 * Share my trip: hands a ready-made message to WhatsApp, SMS or any other
 * app through Android's share sheet. Nothing is tracked or stored by Collective.
 */
fun shareTrip(context: Context, trip: TripDetails, location: LatLng?) {
    val phone = displayPhone(trip.otherPersonPhone) ?: context.getString(R.string.trip_no_phone)
    val text = buildString {
        append(
            context.getString(
                if (trip.iAmDriver) R.string.trip_share_driver else R.string.trip_share_passenger,
                trip.otherPersonName,
                trip.route,
                trip.schedule,
                phone,
            )
        )
        trip.vehicle?.let { append("\n").append(context.getString(R.string.trip_share_vehicle, it)) }
        mapsLink(location)?.let { append("\n").append(context.getString(R.string.trip_share_location, it)) }
    }
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.trip_share)))
    Log.i(TAG, "Trip details shared (location included=${location != null})")
}

/** Opens the dialler with [number] filled in - the user still taps Call, so nothing dials by accident. */
private fun dial(context: Context, number: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No dialler available")
    }
}

/** Opens the SMS app addressed to the emergency contact with the alert written out. */
private fun textEmergencyContact(context: Context, contact: EmergencyContact, trip: TripDetails, location: LatLng?) {
    val body = buildString {
        append(
            context.getString(
                R.string.sos_sms_body,
                trip.route,
                trip.schedule,
                trip.otherPersonName,
                displayPhone(trip.otherPersonPhone) ?: context.getString(R.string.trip_no_phone),
            )
        )
        mapsLink(location)?.let { append("\n").append(context.getString(R.string.trip_share_location, it)) }
    }
    val sms = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${contact.phoneE164}")).putExtra("sms_body", body)
    try {
        context.startActivity(sms)
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No SMS app available")
    }
}

/**
 * The SOS sheet, shown on the day of an accepted ride: call 112 (works on
 * any SA network, even without airtime), call SAPS on 10111, or text the
 * emergency contact from Settings with the trip details and current location.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SosSheet(
    trip: TripDetails,
    emergencyContact: EmergencyContact?,
    location: LatLng?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            Text(
                text = stringResource(R.string.sos_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                text = stringResource(R.string.sos_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        SosAction(Icons.Filled.Sos, stringResource(R.string.sos_call_112), stringResource(R.string.sos_call_112_hint)) {
            Log.w(TAG, "SOS: dialler opened for 112")
            dial(context, "112")
        }
        SosAction(Icons.Filled.LocalPolice, stringResource(R.string.sos_call_saps), stringResource(R.string.sos_call_saps_hint)) {
            Log.w(TAG, "SOS: dialler opened for 10111")
            dial(context, "10111")
        }
        if (emergencyContact != null) {
            SosAction(
                Icons.Filled.Sms,
                stringResource(R.string.sos_text_contact, emergencyContact.name.ifBlank { displayPhone(emergencyContact.phoneE164).orEmpty() }),
                stringResource(R.string.sos_text_contact_hint),
            ) {
                Log.w(TAG, "SOS: alert text opened for the emergency contact")
                textEmergencyContact(context, emergencyContact, trip, location)
            }
        } else {
            ListItem(
                headlineContent = { Text(stringResource(R.string.sos_no_contact)) },
                leadingContent = { Icon(Icons.Filled.Sms, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
        Spacer(modifier = Modifier.navigationBarsPadding().height(16.dp))
    }
}

@Composable
private fun SosAction(icon: ImageVector, label: String, hint: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label, fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text(hint) },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
