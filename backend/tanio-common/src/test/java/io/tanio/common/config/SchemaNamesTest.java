package io.tanio.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.type.TypeFactory;
import org.junit.jupiter.api.Test;

/** The names of the schemas in the OpenAPI, which are the names of the C# client's types (D195). */
class SchemaNamesTest {

    @Test
    void aNestedClassGetsItsOuterClassInFrontUnlessItsNameHasItAlready() {
        assertThat(TanioWeb.typeName(SchemaNamesTest.class)).isEqualTo("SchemaNamesTest");
        assertThat(TanioWeb.typeName(TreasuryInfo.Entry.class)).isEqualTo("TreasuryInfoEntry");
        assertThat(TanioWeb.typeName(GuildBoards.Entry.class)).isEqualTo("GuildBoardsEntry");
        assertThat(TanioWeb.typeName(GuildBoards.GuildBoard.class)).isEqualTo("GuildBoard");
        assertThat(TanioWeb.typeName(Received.ReceivedItem.class)).isEqualTo("ReceivedItem");
    }

    @Test
    void twoClassesWithOneNameStopTheOpenApi() {
        TanioWeb.SchemaNames names = new TanioWeb.SchemaNames();
        assertThat(names.nameForType(TypeFactory.defaultInstance().constructType(TreasuryInfo.Entry.class)))
                .isEqualTo("TreasuryInfoEntry");
        assertThat(names.nameForType(TypeFactory.defaultInstance().constructType(TreasuryInfo.Entry.class)))
                .isEqualTo("TreasuryInfoEntry");
        assertThatThrownBy(() -> names.nameForType(TypeFactory.defaultInstance().constructType(Other.TreasuryInfo.Entry.class)))
                .hasMessageContaining("Two classes have the schema name TreasuryInfoEntry");
    }

    static class TreasuryInfo {
        static class Entry {
        }
    }

    static class GuildBoards {
        static class Entry {
        }

        static class GuildBoard {
        }
    }

    static class Received {
        static class ReceivedItem {
        }
    }

    static class Other {
        static class TreasuryInfo {
            static class Entry {
            }
        }
    }
}
