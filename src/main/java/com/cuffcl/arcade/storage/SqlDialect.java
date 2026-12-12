package com.cuffcl.arcade.storage;

/** The small differences between SQLite and MySQL/MariaDB SQL used by the arcade. */
public enum SqlDialect {
    SQLITE {
        @Override
        public String insertIgnore() {
            return "INSERT OR IGNORE INTO";
        }

        @Override
        public String upsertSuffix(String conflictColumns, String... updateColumns) {
            StringBuilder sb = new StringBuilder(" ON CONFLICT(").append(conflictColumns).append(") DO UPDATE SET ");
            for (int i = 0; i < updateColumns.length; i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(updateColumns[i]).append(" = excluded.").append(updateColumns[i]);
            }
            return sb.toString();
        }

        @Override
        public String textType() {
            return "TEXT";
        }
    },
    MYSQL {
        @Override
        public String insertIgnore() {
            return "INSERT IGNORE INTO";
        }

        @Override
        public String upsertSuffix(String conflictColumns, String... updateColumns) {
            StringBuilder sb = new StringBuilder(" ON DUPLICATE KEY UPDATE ");
            for (int i = 0; i < updateColumns.length; i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(updateColumns[i]).append(" = VALUES(").append(updateColumns[i]).append(")");
            }
            return sb.toString();
        }

        @Override
        public String textType() {
            return "MEDIUMTEXT";
        }
    };

    public abstract String insertIgnore();

    public abstract String upsertSuffix(String conflictColumns, String... updateColumns);

    public abstract String textType();
}
