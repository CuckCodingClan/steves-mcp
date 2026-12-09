package dev.ccc.stevesmcp.core.port.containers;

import java.util.List;

/** Reads Sophisticated Backpacks carried by an online player. Never creates backpack storage. */
public interface BackpackReader {

    int MAX_STACKS = 512;

    /**
     * Backpacks in the player's inventory (main, armour, offhand) and, when Curios is loaded, in Curios slots.
     *
     * @param inventorySlot when not null, only that inventory slot (Curios is then not searched)
     * @param full          also read player-written stack names
     * @throws dev.ccc.stevesmcp.core.tool.ToolNotAvailableException the player is not online
     */
    List<Backpack> find(String player, Integer inventorySlot, boolean full);

    /** An upgrade item in the backpack; {@code enabled} is null when not known. */
    record UpgradeView(int slot, String item, Boolean enabled) {
    }

    /**
     * @param location   {@code inventory} or {@code curios:<slot type>}
     * @param slot       index in the player's inventory or in that Curios slot type
     * @param opened     false when the backpack has no stored contents yet (nothing was ever put in it)
     * @param slots      inventory slots of the backpack (0 when not opened)
     * @param truncated  true when more than {@link #MAX_STACKS} stacks exist
     * @param error      null, or why the contents could not be read
     */
    record Backpack(String location, int slot, String item, boolean opened, int slots,
                    List<ContainerReader.StackView> stacks, List<UpgradeView> upgrades, boolean truncated,
                    String error) {
        public Backpack {
            stacks = List.copyOf(stacks);
            upgrades = List.copyOf(upgrades);
        }
    }
}
