/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
*
* This program is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*
* This program is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with this program.  If not, see <http://www.gnu.org/licenses/>.
*/

package com.boxlabs.hexdroid.push

import android.content.Context
import org.unifiedpush.android.connector.UnifiedPush

/**
 * Owns the device's Web Push subscription over UnifiedPush: the distributor's endpoint, the
 * encryption keys and the per-network registrations, so a bouncer can notify with no connection
 * open.
 */
object WebPushManager {

    private const val PREFS = "hexdroid_webpush"
    private const val KEY_ENDPOINT = "endpoint"
    private const val KEY_AUTH = "auth"
    private const val KEY_P256DH = "p256dh"
    private const val KEY_VAPID = "vapid"

    /** A subscription with its encryption keys, as handed to WEBPUSH REGISTER. */
    data class Subscription(
        val endpoint: String,
        val auth: String,
        val p256dh: String,
    )

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /*
     * One UnifiedPush instance per server key (VAPID). A distributor checking the key rejects
     * pushes signed with another, so a second server with its own key needs its own endpoint;
     * separate endpoints also stop one address linking the user across servers. The first
     * subscription is the "default" instance, as before; another key gets an instance named
     * after a hash of it.
     */
    private const val DEFAULT_INSTANCE = "default"
    private const val KEY_INSTANCES = "instances"

    private fun suffix(instance: String) = if (instance == DEFAULT_INSTANCE) "" else "_$instance"

    /** The instance for a server signing with [vapid]. */
    fun instanceFor(ctx: Context, vapid: String?): String {
        val defaultVapid = prefs(ctx).getString(KEY_VAPID, null)
        // A keyless default is taken over by the first key, as before.
        if (vapid == null || defaultVapid == null || vapid == defaultVapid) return DEFAULT_INSTANCE
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(vapid.toByteArray())
        return "v" + hash.take(8).joinToString("") { "%02x".format(it) }
    }

    /** Every instance registered, with the key each was asked with. */
    private fun instances(ctx: Context): Map<String, String?> {
        val p = prefs(ctx)
        val extra = p.getStringSet(KEY_INSTANCES, emptySet()).orEmpty()
        return (extra + DEFAULT_INSTANCE).associateWith { p.getString(KEY_VAPID + suffix(it), null) }
    }

    /** The default instance's subscription, or null when no distributor has given one yet. */
    fun subscription(ctx: Context): Subscription? = subscriptionFor(ctx, DEFAULT_INSTANCE)

    /** The subscription for a server signing with [vapid], or null if none yet. */
    fun subscription(ctx: Context, vapid: String?): Subscription? = subscriptionFor(ctx, instanceFor(ctx, vapid))

    private fun subscriptionFor(ctx: Context, instance: String): Subscription? {
        val p = prefs(ctx)
        val s = suffix(instance)
        val endpoint = p.getString(KEY_ENDPOINT + s, null) ?: return null
        val auth = p.getString(KEY_AUTH + s, null) ?: return null
        val p256dh = p.getString(KEY_P256DH + s, null) ?: return null
        if (endpoint.isBlank() || auth.isBlank() || p256dh.isBlank()) return null
        return Subscription(endpoint, auth, p256dh)
    }

    /**
     * Record the subscription a distributor just issued for [instance].
     */
    fun storeSubscription(ctx: Context, endpoint: String, auth: String, p256dh: String, instance: String = DEFAULT_INSTANCE) {
        val s = suffix(instance)
        prefs(ctx).edit()
            .putString(KEY_ENDPOINT + s, endpoint)
            .putString(KEY_AUTH + s, auth)
            .putString(KEY_P256DH + s, p256dh)
            .apply()
    }

    /**
     * The VAPID key the current subscription was requested with, or null if none, so callers can
     * spot a keyless subscription a signing server's pushes would be dropped from.
     */
    fun subscribedVapid(ctx: Context): String? = prefs(ctx).getString(KEY_VAPID, null)

    /** Forget [instance]'s subscription (the default one when not given). */
    fun clearSubscription(ctx: Context, instance: String = DEFAULT_INSTANCE) {
        val s = suffix(instance)
        val p = prefs(ctx)
        p.edit()
            .remove(KEY_ENDPOINT + s)
            .remove(KEY_AUTH + s)
            .remove(KEY_P256DH + s)
            .remove(KEY_VAPID + s)
            .putStringSet(KEY_INSTANCES, p.getStringSet(KEY_INSTANCES, emptySet()).orEmpty() - instance)
            .apply()
    }

    /** Distributor apps installed on this device that can carry our push messages. */
    fun availableDistributors(ctx: Context): List<String> = UnifiedPush.getDistributors(ctx)

    /**
     * Ask the saved distributor for an endpoint, bound to [vapid], the server's key. One
     * subscription per device, so the first connected server's key wins. The endpoint arrives at
     * [HexPushService.onNewEndpoint].
     */
    fun register(ctx: Context, vapid: String?) {
        if (UnifiedPush.getAckDistributor(ctx) == null) {
            // Nothing acked yet. The settings screen only offers a choice when more than one
            // distributor is installed, so with exactly one there is nothing to have chosen
            // and returning here left the subscription never requested at all.
            val only = UnifiedPush.getDistributors(ctx).singleOrNull() ?: return
            runCatching { UnifiedPush.saveDistributor(ctx, only) }
        }
        val instance = instanceFor(ctx, vapid)
        remember(ctx, instance, vapid)
        runCatching { UnifiedPush.register(ctx, instance = instance, vapid = vapid) }
    }

    private fun remember(ctx: Context, instance: String, vapid: String?) {
        val p = prefs(ctx)
        val e = p.edit().putString(KEY_VAPID + suffix(instance), vapid)
        if (instance != DEFAULT_INSTANCE) e.putStringSet(KEY_INSTANCES, p.getStringSet(KEY_INSTANCES, emptySet()).orEmpty() + instance)
        e.apply()
    }

    /** Choose [distributor] and immediately ask it for an endpoint for every instance. */
    fun selectDistributor(ctx: Context, distributor: String, vapid: String?) {
        runCatching { UnifiedPush.saveDistributor(ctx, distributor) }
        val known = instances(ctx)
        if (known.size <= 1) {
            remember(ctx, DEFAULT_INSTANCE, vapid ?: known[DEFAULT_INSTANCE])
            runCatching { UnifiedPush.register(ctx, vapid = vapid ?: known[DEFAULT_INSTANCE]) }
            return
        }
        for ((instance, key) in known) runCatching { UnifiedPush.register(ctx, instance = instance, vapid = key) }
    }

    /** The distributor currently in use, or null when none has been chosen or acked. */
    fun currentDistributor(ctx: Context): String? = UnifiedPush.getAckDistributor(ctx)

    /**
     * Tear the subscription down.
     *
     * Only removes it at the distributor. Telling each server to forget the endpoint is
     * the caller's job, because that needs a live connection per network and this object
     * has none.
     */
    fun unregister(ctx: Context) {
        for (instance in instances(ctx).keys) {
            runCatching { UnifiedPush.unregister(ctx, instance) }
            clearSubscription(ctx, instance)
        }
    }
}
