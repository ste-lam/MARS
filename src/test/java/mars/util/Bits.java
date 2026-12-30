package mars.util;

import org.junit.jupiter.params.converter.ConvertWith;
import org.junit.jupiter.params.converter.TypedArgumentConverter;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The 32 bits of a register or an address in the table of a parameterized test, as a hexadecimal number: "0x80000000".
 * JUnit itself converts to an int only up to 0x7fffffff.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@ConvertWith(Bits.Converter.class)
public @interface Bits {

    final class Converter extends TypedArgumentConverter<String, Integer> {

        Converter() {
            super(String.class, Integer.class);
        }

        @Override
        protected Integer convert(String source) {
            if (!source.startsWith("0x"))
                throw new IllegalArgumentException("not a hexadecimal number: " + source);
            return Integer.parseUnsignedInt(source.substring(2), 16);
        }
    }
}