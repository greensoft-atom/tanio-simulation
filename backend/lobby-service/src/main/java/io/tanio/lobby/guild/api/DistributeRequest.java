package io.tanio.lobby.guild.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.lobby.guild.application.Allocation;
import io.tanio.lobby.guild.application.GuildTreasury;
import java.util.List;
import java.util.stream.Collectors;
import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** The leader pays members from the treasury (guild.md §3). */
@Getter
@Setter
class DistributeRequest {

    @NotNull
    @Size(min = 1, max = GuildTreasury.MAX_ALLOCATIONS, message = "1 to " + GuildTreasury.MAX_ALLOCATIONS + " members")
    private List<@NotNull(message = "an empty entry") @Valid Part> allocations;

    @Schema(description = "A predefined phrase of the catalog (no free text between players); empty = none")
    private Integer phraseId;

    List<Allocation> toAllocations() {
        return allocations.stream().map(p -> new Allocation(p.getAccountId(), p.getAmount())).collect(Collectors.toList());
    }

    @Getter
    @Setter
    static class Part {
        @NotNull
        private Long accountId;
        @Schema(description = "Blue gems", example = "100")
        @NotNull
        @Min(value = 1, message = "at least 1")
        @Max(value = 1_000_000, message = "at most 1000000")
        private Long amount;
    }
}
