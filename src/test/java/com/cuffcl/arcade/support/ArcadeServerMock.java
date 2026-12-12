package com.cuffcl.arcade.support;

import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Server mock whose players are {@link ArcadePlayerMock}s. */
// ServerMock itself declares an unchecked generic override (getBanList) that subclasses inherit
@SuppressWarnings("unchecked")
public class ArcadeServerMock extends ServerMock {

    private int created;

    @Override
    public PlayerMock addPlayer() {
        return addPlayer("Player" + created);
    }

    @Override
    public PlayerMock addPlayer(String name) {
        created++;
        ArcadePlayerMock player = new ArcadePlayerMock(this, name);
        addPlayer(player);
        return player;
    }
}
