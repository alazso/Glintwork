/**
 * Built-in mechanics that a definition cannot express: mining, farming, projectiles, hits on players, rage, repair,
 * auras, summons and flight.
 *
 * <p>Mining: the effects area_break, vein_break and tree_break plan the blocks one break takes behind a port that
 * never loads a chunk, then break them through the protection check. The classes that read the server are in the
 * bukkit subpackage.
 *
 * <p>Projectiles: the effect multi_arrow fans extra arrows out beside a shot through a port that launches them.
 *
 * <p>Hits on players: PvpEffect holds the rules every effect on the player a hit struck follows, and reads the
 * entities and the hit through a port. Through the same port, the effect disarm moves one armor piece of that player
 * into a free slot of their inventory, hotbar_shuffle gives each slot of their hotbar the item of another,
 * armor_wear wears down one of their armor pieces, and xp_steal moves experience points from them to the holder.
 *
 * <p>Rage: the effect rage multiplies the hits of a holder by the rage RageStore keeps for it in memory, and shows it
 * through a port that never writes in chat. A listener in the bukkit subpackage ends it on damage, death and a change
 * of world.
 *
 * <p>Repair: the effect repair gives durability back to the worn and held items that carry its enchantment, each at
 * its own level, through a port that writes the damage of the item in its slot in place, and the condition repairable
 * holds when one of them can regain some.
 *
 * <p>Auras: Aura reaches the entities near the wearer that its option foes names, by default players only, and leaves
 * out non-player characters, players with glintwork.bypass.aura and entities that already have what it gives before
 * it reads their standing or takes the budget for them. The effect aura_potion gives harmful potion effects and
 * aura_fire sets on fire, each after asking protection for every entity it reaches.
 *
 * <p>Allies: Allies keeps the allies a summon called, the player each one fights for and the foes of that player,
 * and reserves a slot for each ally so that neither a player nor a square of 3 by 3 chunks holds more than its cap.
 * AllyProfile names the kinds of ally, and AllyStats counts what the summons and the allies did. AllyGuard decides
 * whom an ally may take as its target or hurt, whom a hit makes a foe of the player an ally fights for, and who
 * leaves an ally alone: that player, its friends and the tamed animals of either. AllyRelations puts the allies in
 * the relations, where each stands as the player it fights for, so the effects of a player spare the allies of a
 * friend. A listener in the bukkit subpackage cancels the targets and the hits the guard refuses and the hits on an
 * ally by those who leave it alone, and turns the allies that have no target on a new foe. BukkitAllies in that
 * subpackage takes the allies out of the world: with the player they fight for, when their lifetime ends, at standby,
 * at a reload that drops their enchantment and when the plugin is disabled. It also removes a mob that carries the
 * mark of an ally without being one. The effect summon calls the allies: it reserves their slots, spawns each through
 * the protection check at a free spot near the player and sends it against the target, through the port AllyServer,
 * which BukkitAllies implements, and gives back the cooldown when none came.
 *
 * <p>Flight: the effect flight lets a player in survival or adventure fly in the worlds and regions it lists, and
 * FlightKeeper keeps that flight. It records only the flight it gave and takes away no other; it ends it outside the
 * area, when an enemy comes near (after a warning while the player flies), when the item comes off and at a quit; it
 * keeps a flying player from flying out of the area; and it cancels the fall damage of the landing after a flight
 * ended in the air. It reads and changes players through the port FlightServer, shows why a flight ends through
 * FlightView and counts what it did in FlightStats. A listener in the bukkit subpackage tells it of joins, moves,
 * falls, respawns and changes of world and of game mode.
 *
 * <p>Diagnostics: CombatLines gives the lines of the Combat section, the counts of deaths, of hits on players and of
 * rage, MovementLines those of the Movement and auras section, the counts of the interval tasks and their checks, of
 * repairs, of auras and of flight, and AllyLines those of the Ally summons section, the allies out now and the counts
 * of AllyStats.
 */
package so.alaz.glintwork.mechanic;
