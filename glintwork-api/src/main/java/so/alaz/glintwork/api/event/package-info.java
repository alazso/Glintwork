/**
 * The events Glintwork fires before it changes an enchantment on an item, and before an enchantment acts or breaks
 * more blocks. Each is cancellable and fires on the thread that owns what it is about, before anything changes; its
 * values cannot be changed. Glintwork builds an event only while a listener is registered for it. A listener at
 * {@code MONITOR} that sees one not cancelled knows the change is about to happen, not that it did.
 */
@NullMarked
package so.alaz.glintwork.api.event;

import org.jspecify.annotations.NullMarked;
