package io.github.teams4j.codegen;

import java.util.List;
import java.util.Map;

/** Intermediate representation between the schema parser and the emitters, free of JSON Schema vocabulary. */
public final class Ir {

    private Ir() {}

    /** Everything to be generated. */
    public record Model(List<Union> unions, List<Enum> enums, List<Type> types, List<Marker> markers) {}

    /**
     * A sealed interface absent from the schema that narrows a union to hand-picked members.
     *
     * @param members schema names of the concrete types that go into the {@code permits} clause
     * @param extendsUnion schema name of the union this marker narrows
     */
    public record Marker(String javaName, String description, List<String> members, String extendsUnion) {}

    /**
     * An {@code ImplementationsOf.X} definition from the schema; emitted as a sealed interface.
     *
     * @param members schema names of the concrete types that go into the {@code permits} clause
     */
    public record Union(String schemaName, String javaName, String description, List<String> members) {}

    /** A string enum. The schema's case-insensitive {@code pattern} branch is discarded. */
    public record Enum(String schemaName, String javaName, String description, List<Value> values) {
        /** @param json the wire value */
        public record Value(String json, String javaName) {}
    }

    /**
     * A concrete type; emitted as a record.
     *
     * @param discriminator the JSON {@code type} value, or null for types that carry none
     * @param unions schema names of the unions this type belongs to
     * @param since the Adaptive Cards version that introduced this type, or null
     * @param stringShorthand the property a bare string collapses into, or null
     * @param authorsDiscriminator whether the builder fills in {@code type}; parsing keeps what the card carried
     * @param positionalProps wire names the Kotlin DSL's positional shorthand takes, in order
     * @param positionalDefaults wire name to a Kotlin literal the positional form also sets
     */
    public record Type(
            String schemaName,
            String javaName,
            String packageName,
            String discriminator,
            String description,
            String since,
            String stringShorthand,
            boolean authorsDiscriminator,
            List<String> unions,
            List<Prop> props,
            List<String> positionalProps,
            Map<String, String> positionalDefaults) {}

    /**
     * A property of a concrete type.
     *
     * @param jsonName the wire name, with schema warts such as {@code "rtl?"} normalised
     * @param required whether the schema requires it; never true for the discriminator
     * @param since the Adaptive Cards version that introduced this property, or null
     * @param defaultValue the schema's {@code default}, for documentation only
     */
    public record Prop(
            String jsonName,
            String javaName,
            Ref type,
            String description,
            boolean required,
            String since,
            String defaultValue) {}

    /** The type of a property. The {@code anyOf} nullable idiom is already folded away. */
    public sealed interface Ref {

        /** A primitive schema type. */
        record Prim(Kind kind) implements Ref {
            public enum Kind {
                STRING,
                BOOLEAN,
                NUMBER,
                INTEGER
            }
        }

        /** A reference to another generated type: a union, an enum or a concrete type. */
        record Named(String schemaName) implements Ref {}

        /** An array. */
        record ListOf(Ref element) implements Ref {}

        /** An open-ended object: {@code additionalProperties} with a value schema. */
        record MapOf(Ref value) implements Ref {}

        /** A hand-written model type, named by an {@code overrides.propTypes} entry such as {@code model:Dimension}. */
        record Model(String simpleName) implements Ref {}

        /** A property that cannot be narrowed to one type; emitted as {@code CardValue}. */
        record Opaque(String reason) implements Ref {}
    }
}
