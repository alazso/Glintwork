/**
 * The public API of Glintwork: the enchantments an item stores and those an entity's armor and hands run, and the
 * rules that put an enchantment on an item, through {@link so.alaz.glintwork.api.Glintwork}, which the services
 * manager gives while Glintwork is enabled; the events before an item changes, an enchantment acts or an
 * enchantment breaks more blocks, in {@link so.alaz.glintwork.api.event}; and the sources that tell Glintwork who is
 * friendly, in {@link so.alaz.glintwork.api.relation}.
 *
 * <p>From 1.0.0, the types of this package and its subpackages keep source and binary compatibility within a major
 * version. Before 1.0.0 a minor release may change them, and the changelog says how.
 *
 * <p>Glintwork implements every interface of the API except {@link so.alaz.glintwork.api.relation.RelationSource},
 * which a plugin implements and whose new methods have a default; a plugin calls the others and does not implement
 * them, so a release may add methods to them. An enum may gain constants in a minor release, so a switch over one
 * needs a default branch. Every collection the API returns is unmodifiable, and every value it returns is a snapshot
 * that does not follow later changes, except the texts of {@link so.alaz.glintwork.api.EnchantmentInfo}, which are
 * rendered when asked. No parameter or result is {@code null} unless it is marked {@code @Nullable}.
 */
@NullMarked
package so.alaz.glintwork.api;

import org.jspecify.annotations.NullMarked;
