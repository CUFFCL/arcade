package com.cuffcl.arcade.support;

import java.util.UUID;
import java.util.function.Consumer;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * A player whose data can be saved, like on Paper (MockBukkit does not implement it). Records the
 * saves so tests can check that a restored state reaches the disk before its journal is deleted,
 * and can simulate a failing disk.
 */
public class ArcadePlayerMock extends PlayerMock {

    public int saves;
    public boolean failSaves;
    public Consumer<ArcadePlayerMock> onSave = p -> { };

    public ArcadePlayerMock(ServerMock server, String name) {
        super(server, name);
    }

    public ArcadePlayerMock(ServerMock server, String name, UUID id) {
        super(server, name, id);
    }

    @Override
    public void saveData() {
        if (failSaves) {
            throw new IllegalStateException("simulated disk failure");
        }
        saves++;
        onSave.accept(this);
    }
}
