/**
 * Built-in mechanics that a definition cannot express: mining, farming, projectiles, summons and flight.
 *
 * <p>Mining: the effects area_break, vein_break and tree_break plan the blocks one break takes behind a port that
 * never loads a chunk, then break them through the protection check. The classes that read the server are in the
 * bukkit subpackage.
 *
 * <p>Projectiles: the effect multi_arrow fans extra arrows out beside a shot through a port that launches them.
 */
package so.alaz.glintwork.mechanic;
