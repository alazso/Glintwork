package so.alaz.glintwork.command;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.papermc.paper.command.brigadier.argument.CustomArgumentType;
import java.util.Objects;
import java.util.function.UnaryOperator;

/** One word of a command, read as the name another plugin gave to what the word stands for. */
final class CeWord implements CustomArgumentType.Converted<String, String> {

    private final UnaryOperator<String> convert;

    /** @param convert gives the name Glintwork takes for the typed word */
    CeWord(UnaryOperator<String> convert) {
        this.convert = Objects.requireNonNull(convert, "convert");
    }

    @Override
    public String convert(String word) {
        return convert.apply(word);
    }

    @Override
    public ArgumentType<String> getNativeType() {
        return StringArgumentType.word();
    }
}
