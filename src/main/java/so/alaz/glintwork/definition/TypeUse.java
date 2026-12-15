package so.alaz.glintwork.definition;

import so.alaz.glintwork.engine.Options;

/**
 * One condition, effect or mechanic of a definition.
 *
 * @param type the id of the engine type
 * @param options the options the definition set
 */
public record TypeUse(String type, Options options) {
}
