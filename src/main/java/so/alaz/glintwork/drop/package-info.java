/**
 * The drop and XP transforms: smelting, bonus items and pickup on the drops of a broken block, XP added to a break,
 * the head and XP a kill adds to a death, and a catch from the water that comes up as two. The classes here reach the
 * server through ports. The drops of a block are read and changed in the bukkit subpackage, and those of a death and
 * the item of a catch in {@code engine.bukkit}.
 */
@NullMarked
package so.alaz.glintwork.drop;

import org.jspecify.annotations.NullMarked;
