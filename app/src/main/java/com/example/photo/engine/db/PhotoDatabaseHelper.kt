package com.example.photo.engine.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * SQLite Database Helper managing structured screenshot intelligence tables,
 * foreign key relationships, and SQLite FTS5 full-text indexing.
 */
class PhotoDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        try {
            db.enableWriteAheadLogging()
        } catch (_: Exception) {}
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        ensureDefaultCollections(db)
        ensurePerformanceIndexes(db)
    }

    private fun ensurePerformanceIndexes(db: SQLiteDatabase) {
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_active_lookup ON images(is_hidden, is_recycled, date_added DESC);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_categories_img ON image_categories(image_id);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_categories_cat_img ON image_categories(category_id, image_id);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_collections_img ON image_collections(image_id);")
        } catch (_: Exception) {}
    }

    private fun ensureDefaultCollections(db: SQLiteDatabase) {
        try {
            db.execSQL(
                """
                INSERT OR IGNORE INTO collections (id, name, description, is_auto, is_favorite, created_at, updated_at)
                VALUES 
                    ('col_favorites', 'Favorites', 'Your favorite screenshots', 1, 1, 0, 0),
                    ('col_saved', 'Saved Items', 'Bookmarked for reference', 1, 0, 0, 0),
                    ('col_tagged', 'Tagged', 'Photos with custom tags', 1, 0, 0, 0);
                """.trimIndent()
            )
        } catch (_: Exception) {}
    }

    override fun onCreate(db: SQLiteDatabase) {
        // 1. Core Images Table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS images (
                id INTEGER PRIMARY KEY,
                uri TEXT NOT NULL,
                file_path TEXT NOT NULL,
                filename TEXT NOT NULL,
                mime_type TEXT,
                size_bytes INTEGER NOT NULL DEFAULT 0,
                width INTEGER NOT NULL DEFAULT 0,
                height INTEGER NOT NULL DEFAULT 0,
                date_added INTEGER NOT NULL,
                date_modified INTEGER NOT NULL,
                sha256_hash TEXT,
                dhash TEXT,
                phash TEXT,
                is_screenshot INTEGER NOT NULL DEFAULT 1,
                is_favorite INTEGER NOT NULL DEFAULT 0,
                is_hidden INTEGER NOT NULL DEFAULT 0,
                is_recycled INTEGER NOT NULL DEFAULT 0,
                recycled_at INTEGER,
                status TEXT NOT NULL DEFAULT 'PENDING',
                analysis_version TEXT,
                analysis_timestamp INTEGER,
                vault_file_path TEXT,
                original_relative_path TEXT,
                original_display_name TEXT,
                original_mime_type TEXT,
                original_date_taken INTEGER,
                hidden_by_folder_id TEXT,
                thumbnail_path TEXT,
                cached_source_modified INTEGER NOT NULL DEFAULT 0,
                cached_source_size INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_date_added ON images(date_added DESC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_sha256 ON images(sha256_hash);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_dhash ON images(dhash);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_recycled ON images(is_recycled);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_hidden ON images(is_hidden);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_vault ON images(vault_file_path);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_hidden_by_folder ON images(hidden_by_folder_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_active_lookup ON images(is_hidden, is_recycled, date_added DESC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_categories_img ON image_categories(image_id);")

        // 2. OCR Data Table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ocr_data (
                image_id INTEGER PRIMARY KEY,
                raw_text TEXT NOT NULL,
                normalized_text TEXT NOT NULL,
                blocks_json TEXT,
                detected_language TEXT,
                confidence REAL,
                ocr_quality REAL,
                extracted_at INTEGER NOT NULL,
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )

        // 3. FTS Virtual Table for Lightning-Fast Full-Text Search (FTS5 with FTS4 fallback)
        try {
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS search_fts USING fts5(
                    image_id UNINDEXED,
                    title,
                    content,
                    tags,
                    topics,
                    concepts
                );
                """.trimIndent()
            )
        } catch (_: Exception) {
            try {
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS search_fts USING fts4(
                        image_id,
                        title,
                        content,
                        tags,
                        topics,
                        concepts
                    );
                    """.trimIndent()
                )
            } catch (_: Exception) {
            }
        }

        // 4. Categories Table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS categories (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL UNIQUE,
                icon_name TEXT NOT NULL DEFAULT 'folder',
                color_hex TEXT,
                parent_id TEXT,
                is_hidden INTEGER NOT NULL DEFAULT 0,
                is_user_created INTEGER NOT NULL DEFAULT 0,
                is_new INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                FOREIGN KEY (parent_id) REFERENCES categories(id) ON DELETE SET NULL
            );
            """.trimIndent()
        )

        // 5. Image Category Associations (Multi-label classification with provenance)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS image_categories (
                image_id INTEGER NOT NULL,
                category_id TEXT NOT NULL,
                is_primary INTEGER NOT NULL DEFAULT 0,
                confidence REAL NOT NULL DEFAULT 1.0,
                provenance TEXT NOT NULL DEFAULT 'AI_GENERATED',
                assigned_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (image_id, category_id),
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE,
                FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_categories_cat ON image_categories(category_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_categories_prov ON image_categories(provenance);")

        // 6. Collections Table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS collections (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                is_auto INTEGER NOT NULL DEFAULT 0,
                is_favorite INTEGER NOT NULL DEFAULT 0,
                is_hidden INTEGER NOT NULL DEFAULT 0,
                is_new INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_categories_hidden ON categories(is_hidden);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_collections_hidden ON collections(is_hidden);")

        // 7. Image Collection Associations
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS image_collections (
                image_id INTEGER NOT NULL,
                collection_id TEXT NOT NULL,
                added_at INTEGER NOT NULL,
                PRIMARY KEY (image_id, collection_id),
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE,
                FOREIGN KEY (collection_id) REFERENCES collections(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )

        // 8. Analysis Metadata Table (Intelligence Signals)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS analysis_metadata (
                image_id INTEGER PRIMARY KEY,
                ai_title TEXT,
                ai_description TEXT,
                topic TEXT,
                subtopic TEXT,
                content_type TEXT,
                purpose TEXT,
                source_platform TEXT,
                tags_csv TEXT,
                concepts_csv TEXT,
                confidence REAL,
                confidence_level TEXT DEFAULT 'MEDIUM',
                uncertainty_reasons_csv TEXT,
                explanation TEXT,
                model_version TEXT,
                analyzed_at INTEGER NOT NULL,
                understanding_json TEXT,
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )

        // 9. Embeddings Table (Normalized vision vectors)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS embeddings (
                image_id INTEGER PRIMARY KEY,
                dimension INTEGER NOT NULL,
                vector_blob BLOB NOT NULL,
                created_at INTEGER NOT NULL,
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )

        // 10. User Corrections / Feedback Table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS user_corrections (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                image_id INTEGER NOT NULL,
                field_name TEXT NOT NULL DEFAULT 'category',
                original_value TEXT,
                corrected_value TEXT NOT NULL,
                notes TEXT,
                timestamp INTEGER NOT NULL,
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )

        // 11. Duplicate Clusters Table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS duplicate_clusters (
                cluster_id TEXT NOT NULL,
                canonical_image_id INTEGER NOT NULL,
                member_image_id INTEGER NOT NULL,
                similarity_score REAL NOT NULL,
                duplicate_type TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                PRIMARY KEY (cluster_id, member_image_id),
                FOREIGN KEY (canonical_image_id) REFERENCES images(id) ON DELETE CASCADE,
                FOREIGN KEY (member_image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )

        // 12. Persistent Processing Queue (Phase 6)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS processing_queue (
                image_id INTEGER PRIMARY KEY,
                uri TEXT NOT NULL,
                stage TEXT NOT NULL DEFAULT 'PENDING',
                priority INTEGER NOT NULL DEFAULT 50,
                state TEXT NOT NULL DEFAULT 'PENDING',
                retry_count INTEGER NOT NULL DEFAULT 0,
                max_retries INTEGER NOT NULL DEFAULT 3,
                last_attempt_timestamp INTEGER,
                next_retry_timestamp INTEGER,
                error_details TEXT,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                required_analysis_version TEXT NOT NULL DEFAULT 'Unified-v2:mobilenet_v3_small-v1',
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_processing_queue_state_priority ON processing_queue(state, priority DESC, created_at ASC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_processing_queue_updated ON processing_queue(updated_at);")

        // 13. Scan Checkpoints (Phase 6 incremental sync)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS scan_checkpoints (
                checkpoint_key TEXT PRIMARY KEY,
                last_scan_timestamp INTEGER NOT NULL DEFAULT 0,
                last_media_id INTEGER NOT NULL DEFAULT 0,
                last_generation INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )

        // 14. Persistent User Feedback Log (Phase 7)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS user_feedback (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                image_id INTEGER NOT NULL,
                category_id TEXT,
                category_name TEXT NOT NULL,
                feedback_type TEXT NOT NULL,
                previous_category TEXT,
                corrected_category TEXT,
                provenance TEXT NOT NULL DEFAULT 'USER',
                timestamp INTEGER NOT NULL,
                model_version TEXT,
                confidence_score REAL,
                notes TEXT,
                learning_applied INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_user_feedback_image ON user_feedback(image_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_user_feedback_type ON user_feedback(feedback_type);")

        // 15. Negative Feedback / Rejected Categories (Phase 7)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS rejected_categories (
                image_id INTEGER NOT NULL,
                category_id TEXT NOT NULL,
                category_name TEXT NOT NULL,
                rejected_at INTEGER NOT NULL,
                PRIMARY KEY (image_id, category_id),
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rejected_categories_cat ON rejected_categories(category_id);")

        // 16. Adaptive Learning Rules (Phase 7 Local Adaptation)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS adaptive_learning_rules (
                rule_id TEXT PRIMARY KEY,
                rule_type TEXT NOT NULL,
                source_concept TEXT NOT NULL,
                target_category_id TEXT NOT NULL,
                target_category_name TEXT NOT NULL,
                confidence_weight REAL NOT NULL DEFAULT 1.0,
                support_count INTEGER NOT NULL DEFAULT 1,
                rejection_count INTEGER NOT NULL DEFAULT 0,
                last_applied_at INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                is_active INTEGER NOT NULL DEFAULT 1
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_learning_rules_concept ON adaptive_learning_rules(source_concept);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_learning_rules_target ON adaptive_learning_rules(target_category_name);")

        // Seed default system collections
        ensureDefaultCollections(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Non-destructive migrations
        if (oldVersion < 2) {
            try {
                db.execSQL("ALTER TABLE user_corrections ADD COLUMN field_name TEXT NOT NULL DEFAULT 'category';")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE user_corrections ADD COLUMN original_value TEXT;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE user_corrections ADD COLUMN corrected_value TEXT NOT NULL DEFAULT '';")
            } catch (_: Exception) {}
            try {
                db.execSQL("UPDATE user_corrections SET corrected_value = corrected_category WHERE corrected_value = '' AND corrected_category IS NOT NULL;")
            } catch (_: Exception) {}
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_sha256 ON images(sha256_hash);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_dhash ON images(dhash);")
        }
        if (oldVersion < 3) {
            try {
                db.execSQL("ALTER TABLE analysis_metadata ADD COLUMN understanding_json TEXT;")
            } catch (_: Exception) {}
        }
        if (oldVersion < 4) {
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS processing_queue (
                        image_id INTEGER PRIMARY KEY,
                        uri TEXT NOT NULL,
                        stage TEXT NOT NULL DEFAULT 'PENDING',
                        priority INTEGER NOT NULL DEFAULT 50,
                        state TEXT NOT NULL DEFAULT 'PENDING',
                        retry_count INTEGER NOT NULL DEFAULT 0,
                        max_retries INTEGER NOT NULL DEFAULT 3,
                        last_attempt_timestamp INTEGER,
                        next_retry_timestamp INTEGER,
                        error_details TEXT,
                        created_at INTEGER NOT NULL,
                        updated_at INTEGER NOT NULL,
                        required_analysis_version TEXT NOT NULL DEFAULT 'Unified-v2:mobilenet_v3_small-v1',
                        FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
                    );
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_processing_queue_state_priority ON processing_queue(state, priority DESC, created_at ASC);")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_processing_queue_updated ON processing_queue(updated_at);")
            } catch (_: Exception) {}
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS scan_checkpoints (
                        checkpoint_key TEXT PRIMARY KEY,
                        last_scan_timestamp INTEGER NOT NULL DEFAULT 0,
                        last_media_id INTEGER NOT NULL DEFAULT 0,
                        last_generation INTEGER NOT NULL DEFAULT 0,
                        updated_at INTEGER NOT NULL DEFAULT 0
                    );
                    """.trimIndent()
                )
            } catch (_: Exception) {}
        }
        if (oldVersion < 5) {
            try {
                db.execSQL("ALTER TABLE image_categories ADD COLUMN provenance TEXT NOT NULL DEFAULT 'AI_GENERATED';")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE image_categories ADD COLUMN assigned_at INTEGER NOT NULL DEFAULT 0;")
            } catch (_: Exception) {}
            try {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_categories_prov ON image_categories(provenance);")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE analysis_metadata ADD COLUMN confidence_level TEXT DEFAULT 'MEDIUM';")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE analysis_metadata ADD COLUMN uncertainty_reasons_csv TEXT;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE analysis_metadata ADD COLUMN explanation TEXT;")
            } catch (_: Exception) {}
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS user_feedback (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        image_id INTEGER NOT NULL,
                        category_id TEXT,
                        category_name TEXT NOT NULL,
                        feedback_type TEXT NOT NULL,
                        previous_category TEXT,
                        corrected_category TEXT,
                        provenance TEXT NOT NULL DEFAULT 'USER',
                        timestamp INTEGER NOT NULL,
                        model_version TEXT,
                        confidence_score REAL,
                        notes TEXT,
                        learning_applied INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
                    );
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_user_feedback_image ON user_feedback(image_id);")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_user_feedback_type ON user_feedback(feedback_type);")
            } catch (_: Exception) {}
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS rejected_categories (
                        image_id INTEGER NOT NULL,
                        category_id TEXT NOT NULL,
                        category_name TEXT NOT NULL,
                        rejected_at INTEGER NOT NULL,
                        PRIMARY KEY (image_id, category_id),
                        FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
                    );
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_rejected_categories_cat ON rejected_categories(category_id);")
            } catch (_: Exception) {}
            try {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS adaptive_learning_rules (
                        rule_id TEXT PRIMARY KEY,
                        rule_type TEXT NOT NULL,
                        source_concept TEXT NOT NULL,
                        target_category_id TEXT NOT NULL,
                        target_category_name TEXT NOT NULL,
                        confidence_weight REAL NOT NULL DEFAULT 1.0,
                        support_count INTEGER NOT NULL DEFAULT 1,
                        rejection_count INTEGER NOT NULL DEFAULT 0,
                        last_applied_at INTEGER NOT NULL DEFAULT 0,
                        created_at INTEGER NOT NULL,
                        updated_at INTEGER NOT NULL,
                        is_active INTEGER NOT NULL DEFAULT 1
                    );
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_learning_rules_concept ON adaptive_learning_rules(source_concept);")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_learning_rules_target ON adaptive_learning_rules(target_category_name);")
            } catch (_: Exception) {}
        }
        if (oldVersion < 6) {
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN is_hidden INTEGER NOT NULL DEFAULT 0;")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_hidden ON images(is_hidden);")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE categories ADD COLUMN is_hidden INTEGER NOT NULL DEFAULT 0;")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_categories_hidden ON categories(is_hidden);")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE collections ADD COLUMN is_hidden INTEGER NOT NULL DEFAULT 0;")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_collections_hidden ON collections(is_hidden);")
            } catch (_: Exception) {}
        }
        if (oldVersion < 7) {
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN vault_file_path TEXT;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN original_relative_path TEXT;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN original_display_name TEXT;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN original_mime_type TEXT;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN original_date_taken INTEGER;")
            } catch (_: Exception) {}
            try {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_vault ON images(vault_file_path);")
            } catch (_: Exception) {}
        }
        if (oldVersion < 8) {
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN hidden_by_folder_id TEXT;")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_hidden_by_folder ON images(hidden_by_folder_id);")
            } catch (_: Exception) {}
        }
        if (oldVersion < 9) {
            try {
                db.execSQL("ALTER TABLE categories ADD COLUMN is_new INTEGER NOT NULL DEFAULT 0;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE collections ADD COLUMN is_new INTEGER NOT NULL DEFAULT 0;")
            } catch (_: Exception) {}
        }
        if (oldVersion < 10) {
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN thumbnail_path TEXT;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN cached_source_modified INTEGER NOT NULL DEFAULT 0;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN cached_source_size INTEGER NOT NULL DEFAULT 0;")
            } catch (_: Exception) {}
        }
    }

    companion object {
        const val DATABASE_NAME = "screenshot_intelligence.db"
        const val DATABASE_VERSION = 10

        @Volatile
        private var instance: PhotoDatabaseHelper? = null

        fun getInstance(context: Context): PhotoDatabaseHelper =
            instance ?: synchronized(this) {
                instance ?: PhotoDatabaseHelper(context.applicationContext).also { instance = it }
            }
    }
}
