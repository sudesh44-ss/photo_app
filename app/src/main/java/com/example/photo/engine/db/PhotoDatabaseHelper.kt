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
        ensureMomentsTables(db)
        ensureVideoProgressTable(db)
        ensureVideoChaptersTable(db)
        ensureVideoSkipSegmentsTable(db)
        ensureVideoBookmarksTable(db)
        ensureBatch2StudyAndVaultTables(db)
        ensureBatch3TablesAndColumns(db)
        ensureVideoMediaColumns(db)
        ensureNotificationsTable(db)
        ensureSmartFoldersTables(db)
        ensureSemanticAndHighPrecisionFaceTables(db)
        ensureDefaultCollections(db)
        ensureSimilarCollectionColumns(db)
        ensurePeopleGenderColumns(db)
        ensurePoseBucketColumns(db)
        ensureCameraExifColumns(db)
        ensurePeopleCreatedAtColumns(db)
        ensurePreservedPeopleMetadataTable(db)
        ensureFaceConfidenceColumns(db)
        ensurePerformanceIndexes(db)
        ensureEphemeralExpiryColumns(db)
        ensureMagicFeaturesV7Columns(db)
        ensureSixStageFacePipelineSchema(db)
        ensurePromptHistoryTable(db)
        ensureGoogleCloudTables(db)
        migrateCloudMediaSchemaV52(db)
        ensureFaceAdaptiveLearningTables(db)
        ensureBlurDetectionColumns(db)
        ensureFaceReviewStatusColumns(db)
    }

    private fun ensureFaceConfidenceColumns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN confidence_percent INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN runner_up_cluster_id INTEGER;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN runner_up_confidence_percent INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN is_user_verified INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN calibration_breakdown TEXT NOT NULL DEFAULT '';") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN nudge_dismissed INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
    }

    private fun ensurePreservedPeopleMetadataTable(db: SQLiteDatabase) {
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS preserved_people_metadata (
                    snapshot_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT,
                    custom_sort_order INTEGER NOT NULL DEFAULT 2147483647,
                    is_hidden INTEGER NOT NULL DEFAULT 0,
                    custom_feature_media_uri TEXT,
                    hide_from_memories INTEGER NOT NULL DEFAULT 0,
                    memory_preference TEXT NOT NULL DEFAULT 'DEFAULT',
                    gender TEXT NOT NULL DEFAULT 'UNKNOWN',
                    gender_manual_override INTEGER NOT NULL DEFAULT 0,
                    created_at INTEGER NOT NULL DEFAULT 0,
                    embedding_blob BLOB,
                    image_ids_csv TEXT NOT NULL DEFAULT '',
                    restored INTEGER NOT NULL DEFAULT 0
                );
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_preserved_people_restored ON preserved_people_metadata(restored);")
        } catch (_: Exception) {}
    }

    private fun ensurePeopleCreatedAtColumns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE people ADD COLUMN created_at INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE cloud_people ADD COLUMN created_at INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
    }

    private fun ensureCameraExifColumns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE images ADD COLUMN is_selfie INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN has_camera_exif INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
    }

    private fun ensurePoseBucketColumns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE face_exemplars ADD COLUMN pose_bucket TEXT NOT NULL DEFAULT 'FRONT';") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE face_exemplars ADD COLUMN yaw_deg REAL NOT NULL DEFAULT 0;") } catch (_: Exception) {}
    }

    private fun ensurePeopleGenderColumns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE people ADD COLUMN gender TEXT NOT NULL DEFAULT 'UNKNOWN';") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE people ADD COLUMN male_votes INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE people ADD COLUMN female_votes INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE people ADD COLUMN gender_manual_override INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
    }

    private fun ensureSimilarCollectionColumns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE images ADD COLUMN similar_group_id INTEGER DEFAULT NULL;") } catch (_: Exception) {}
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_similar_group ON images(similar_group_id);")
        } catch (_: Exception) {}
    }

    private fun ensureVideoMediaColumns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE images ADD COLUMN is_video INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN duration_ms INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN bucket_id TEXT;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN bucket_name TEXT;") } catch (_: Exception) {}
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_video_active ON images(is_video, is_hidden, is_recycled, is_archived, date_added DESC);")
        } catch (_: Exception) {}
    }

    private fun ensurePerformanceIndexes(db: SQLiteDatabase) {
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_archived ON images(is_archived);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_active_lookup ON images(is_hidden, is_recycled, is_archived, date_added DESC);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_screenshot_active ON images(is_screenshot, is_hidden, is_recycled, is_archived, date_added DESC);")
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
                is_archived INTEGER NOT NULL DEFAULT 0,
                is_recycled INTEGER NOT NULL DEFAULT 0,
                is_duplicate INTEGER NOT NULL DEFAULT 0,
                is_failed INTEGER NOT NULL DEFAULT 0,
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
                cached_source_size INTEGER NOT NULL DEFAULT 0,
                location_name TEXT,
                is_video INTEGER NOT NULL DEFAULT 0,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                bucket_id TEXT,
                bucket_name TEXT,
                similar_group_id INTEGER DEFAULT NULL,
                is_selfie INTEGER NOT NULL DEFAULT 0,
                has_camera_exif INTEGER NOT NULL DEFAULT 0,
                ephemeral_category TEXT DEFAULT NULL,
                auto_expire_enabled INTEGER NOT NULL DEFAULT 0,
                expires_at_timestamp_ms INTEGER DEFAULT NULL,
                is_emergency_ice INTEGER NOT NULL DEFAULT 0,
                authenticity_seal_status TEXT DEFAULT NULL,
                authenticity_seal_signature TEXT DEFAULT NULL,
                authenticity_sealed_sha256 TEXT DEFAULT NULL,
                authenticity_sealed_at_ms INTEGER DEFAULT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_ephemeral_expiry ON images(auto_expire_enabled, expires_at_timestamp_ms);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_emergency_ice ON images(is_emergency_ice, is_recycled);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_date_added ON images(date_added DESC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_sha256 ON images(sha256_hash);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_dhash ON images(dhash);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_recycled ON images(is_recycled);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_hidden ON images(is_hidden);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_archived ON images(is_archived);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_duplicate ON images(is_duplicate);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_similar_group ON images(similar_group_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_failed ON images(is_failed);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_vault ON images(vault_file_path);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_hidden_by_folder ON images(hidden_by_folder_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_active_lookup ON images(is_hidden, is_recycled, is_archived, date_added DESC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_screenshot_active ON images(is_screenshot, is_hidden, is_recycled, is_archived, date_added DESC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_video_active ON images(is_video, is_hidden, is_recycled, is_archived, date_added DESC);")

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
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_categories_img ON image_categories(image_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_categories_cat ON image_categories(category_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_categories_cat_img ON image_categories(category_id, image_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_categories_prov ON image_categories(provenance);")

        // 6. Collections Table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS collections (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                cover_screenshot_id INTEGER,
                is_auto INTEGER NOT NULL DEFAULT 0,
                is_favorite INTEGER NOT NULL DEFAULT 0,
                is_hidden INTEGER NOT NULL DEFAULT 0,
                is_new INTEGER NOT NULL DEFAULT 0,
                is_pinned INTEGER NOT NULL DEFAULT 0,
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
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_collections_img ON image_collections(image_id);")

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

        // 17. People & On-Device Face Clustering Tables (v13)
        ensurePeopleTables(db)

        // 18. Persisted Chronological Moments Tables (v17)
        ensureMomentsTables(db)

        // 19. Video Playback Resume Progress Table (v18)
        ensureVideoProgressTable(db)

        // 20. Local Activity Notifications Inbox Table (v19)
        ensureNotificationsTable(db)

        // Seed default system collections and smart document folders
        ensureMomentsTables(db)
        ensureVideoProgressTable(db)
        ensureVideoChaptersTable(db)
        ensureVideoSkipSegmentsTable(db)
        ensureVideoBookmarksTable(db)
        ensureBatch2StudyAndVaultTables(db)
        ensureBatch3TablesAndColumns(db)
        ensureNotificationsTable(db)
        ensureSmartFoldersTables(db)
        ensureGoogleCloudTables(db)
        ensurePlaceLocationTables(db)
        ensureSemanticAndHighPrecisionFaceTables(db)
        ensurePreservedPeopleMetadataTable(db)
        ensureDefaultCollections(db)
    }

    private fun ensureSemanticAndHighPrecisionFaceTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS image_semantic_embeddings (
                image_id INTEGER PRIMARY KEY,
                dimension INTEGER NOT NULL,
                embedding_blob BLOB NOT NULL,
                top_scene TEXT,
                top_score REAL NOT NULL DEFAULT 0,
                second_score REAL NOT NULL DEFAULT 0,
                scene_margin REAL NOT NULL DEFAULT 0,
                model_version TEXT NOT NULL DEFAULT 'MobileCLIP-S0-INT8',
                updated_at INTEGER NOT NULL,
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_semantic_emb_scene ON image_semantic_embeddings(top_scene);")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS face_exemplars (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                person_id INTEGER NOT NULL,
                image_id INTEGER NOT NULL,
                embedding_blob BLOB NOT NULL,
                quality_score REAL NOT NULL DEFAULT 0,
                pose_bucket TEXT NOT NULL DEFAULT 'FRONT',
                yaw_deg REAL NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                UNIQUE(person_id, image_id),
                FOREIGN KEY (person_id) REFERENCES people(person_id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_face_exemplars_person ON face_exemplars(person_id, quality_score DESC);")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS face_review_suggestions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source_person_id INTEGER NOT NULL,
                target_person_id INTEGER NOT NULL,
                similarity REAL NOT NULL,
                margin REAL NOT NULL DEFAULT 0,
                status TEXT NOT NULL DEFAULT 'PENDING',
                created_at INTEGER NOT NULL,
                UNIQUE(source_person_id, target_person_id),
                FOREIGN KEY (source_person_id) REFERENCES people(person_id) ON DELETE CASCADE,
                FOREIGN KEY (target_person_id) REFERENCES people(person_id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_face_review_status ON face_review_suggestions(status);")
        try { db.execSQL("ALTER TABLE people ADD COLUMN custom_feature_media_uri TEXT;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE people ADD COLUMN hide_from_memories INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE people ADD COLUMN memory_preference TEXT NOT NULL DEFAULT 'DEFAULT';") } catch (_: Exception) {}
    }

    private fun ensurePlaceLocationTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS place_cache (
                place_bucket_key TEXT PRIMARY KEY,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                primary_title TEXT NOT NULL,
                subtitle TEXT NOT NULL DEFAULT '',
                resolved_at INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_locations (
                media_id INTEGER NOT NULL,
                media_type TEXT NOT NULL DEFAULT 'IMAGE',
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                place_bucket_key TEXT NOT NULL,
                place_name TEXT,
                place_subtitle TEXT,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (media_id, media_type)
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_locations_bucket ON media_locations(place_bucket_key);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_locations_place ON media_locations(place_name);")
    }

    private fun ensureGoogleCloudTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS connected_google_accounts (
                sub_id TEXT PRIMARY KEY,
                email TEXT NOT NULL,
                display_name TEXT NOT NULL,
                avatar_url TEXT,
                added_at INTEGER NOT NULL,
                last_synced_at INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cloud_media (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                owner_sub_id TEXT NOT NULL,
                media_item_id TEXT NOT NULL,
                session_id TEXT NOT NULL DEFAULT '',
                mime_type TEXT NOT NULL DEFAULT 'image/jpeg',
                filename TEXT NOT NULL,
                create_time_ms INTEGER NOT NULL,
                width INTEGER NOT NULL DEFAULT 0,
                height INTEGER NOT NULL DEFAULT 0,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                cached_base_url TEXT NOT NULL,
                base_url_fetched_at INTEGER NOT NULL,
                album_name TEXT,
                is_screenshot INTEGER NOT NULL DEFAULT 0,
                is_recycled INTEGER NOT NULL DEFAULT 0,
                recycled_at INTEGER NOT NULL DEFAULT 0,
                is_favorite INTEGER NOT NULL DEFAULT 0,
                face_scanned INTEGER NOT NULL DEFAULT 0,
                source_type TEXT NOT NULL DEFAULT 'GOOGLE_PICKER',
                local_vault_path TEXT NOT NULL DEFAULT '',
                b2_object_key TEXT NOT NULL DEFAULT '',
                thumb_object_key TEXT NOT NULL DEFAULT '',
                sha256_hash TEXT NOT NULL DEFAULT '',
                is_encrypted INTEGER NOT NULL DEFAULT 0,
                size_bytes INTEGER NOT NULL DEFAULT 0,
                UNIQUE(owner_sub_id, media_item_id)
            );
            """.trimIndent()
        )
        migrateCloudMediaAddFavoriteIfMissing(db)
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_cloud_media_owner ON cloud_media(owner_sub_id, is_recycled, create_time_ms DESC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_cloud_media_source ON cloud_media(owner_sub_id, source_type, is_recycled);")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS b2_vault_accounts (
                bucket_id TEXT PRIMARY KEY NOT NULL,
                label TEXT NOT NULL,
                key_id TEXT NOT NULL,
                bucket_name TEXT NOT NULL,
                s3_endpoint TEXT NOT NULL,
                region TEXT NOT NULL DEFAULT '',
                storage_used_bytes INTEGER NOT NULL DEFAULT 0,
                quota_bytes INTEGER NOT NULL DEFAULT 10737418240,
                is_active INTEGER NOT NULL DEFAULT 0,
                encryption_enabled INTEGER NOT NULL DEFAULT 0,
                last_synced_at INTEGER NOT NULL DEFAULT 0,
                catalog_etag TEXT NOT NULL DEFAULT '',
                connected_at INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cloud_people (
                person_id INTEGER PRIMARY KEY AUTOINCREMENT,
                owner_sub_id TEXT NOT NULL,
                name TEXT,
                avatar_path TEXT NOT NULL,
                embedding_blob BLOB NOT NULL,
                avatar_score REAL NOT NULL DEFAULT 0,
                is_hidden INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_cloud_people_owner ON cloud_people(owner_sub_id, is_hidden);")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cloud_image_people (
                owner_sub_id TEXT NOT NULL,
                cloud_media_id INTEGER NOT NULL,
                person_id INTEGER NOT NULL,
                face_bounds TEXT NOT NULL DEFAULT '',
                PRIMARY KEY (owner_sub_id, cloud_media_id, person_id)
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_cloud_image_people_person ON cloud_image_people(owner_sub_id, person_id);")
    }

    private fun ensurePeopleTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS people (
                person_id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT,
                avatar_path TEXT NOT NULL,
                embedding_blob BLOB NOT NULL,
                avatar_score REAL NOT NULL DEFAULT 0,
                is_hidden INTEGER NOT NULL DEFAULT 0,
                custom_sort_order INTEGER NOT NULL DEFAULT 2147483647,
                custom_feature_media_uri TEXT,
                hide_from_memories INTEGER NOT NULL DEFAULT 0,
                memory_preference TEXT NOT NULL DEFAULT 'DEFAULT',
                gender TEXT NOT NULL DEFAULT 'UNKNOWN',
                male_votes INTEGER NOT NULL DEFAULT 0,
                female_votes INTEGER NOT NULL DEFAULT 0,
                gender_manual_override INTEGER NOT NULL DEFAULT 0,
                is_current_user INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS image_people (
                image_id INTEGER NOT NULL,
                person_id INTEGER NOT NULL,
                face_bounds TEXT NOT NULL DEFAULT '',
                confidence_percent INTEGER NOT NULL DEFAULT 0,
                runner_up_cluster_id INTEGER,
                runner_up_confidence_percent INTEGER NOT NULL DEFAULT 0,
                is_user_verified INTEGER NOT NULL DEFAULT 0,
                calibration_breakdown TEXT NOT NULL DEFAULT '',
                nudge_dismissed INTEGER NOT NULL DEFAULT 0,
                quality_score REAL NOT NULL DEFAULT 0,
                yaw_angle REAL NOT NULL DEFAULT 0,
                is_anchor INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (image_id, person_id),
                FOREIGN KEY (person_id) REFERENCES people(person_id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_people_person ON image_people(person_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_people_image ON image_people(image_id);")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS face_scan_history (
                image_id INTEGER PRIMARY KEY,
                scanned_at INTEGER NOT NULL,
                scan_version INTEGER NOT NULL DEFAULT 7
            );
            """.trimIndent()
        )
        ensureSixStageFacePipelineSchema(db)
    }

    private fun ensureMomentsTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS moments (
                moment_id INTEGER PRIMARY KEY AUTOINCREMENT,
                cluster_key TEXT NOT NULL UNIQUE,
                custom_title TEXT,
                date_label TEXT NOT NULL,
                subtitle_date_range TEXT,
                timestamp INTEGER NOT NULL,
                is_suggested INTEGER NOT NULL DEFAULT 0,
                is_hidden INTEGER NOT NULL DEFAULT 0,
                layout_style TEXT NOT NULL DEFAULT 'HERO_COLLAGE',
                is_shared INTEGER NOT NULL DEFAULT 0,
                share_token TEXT,
                auto_add_cluster_ids TEXT NOT NULL DEFAULT '',
                notify_new_activity INTEGER NOT NULL DEFAULT 1,
                dismissed_activity_banner INTEGER NOT NULL DEFAULT 0,
                members_csv TEXT NOT NULL DEFAULT 'You'
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_moments_sort ON moments(is_hidden, is_suggested, timestamp DESC);")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS moment_images (
                moment_id INTEGER NOT NULL,
                image_id INTEGER NOT NULL,
                PRIMARY KEY (moment_id, image_id),
                FOREIGN KEY (moment_id) REFERENCES moments(moment_id) ON DELETE CASCADE,
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_moment_images_moment ON moment_images(moment_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_moment_images_image ON moment_images(image_id);")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS moment_activity (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                moment_id INTEGER NOT NULL,
                author_label TEXT NOT NULL,
                message TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                FOREIGN KEY (moment_id) REFERENCES moments(moment_id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_moment_activity_moment ON moment_activity(moment_id, created_at DESC);")
    }

    private fun ensureVideoProgressTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS video_progress (
                video_uri TEXT PRIMARY KEY,
                last_position_ms INTEGER NOT NULL DEFAULT 0,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_video_progress_updated ON video_progress(updated_at DESC);")
    }

    private fun ensureVideoChaptersTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS video_chapters (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                video_uri TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                title TEXT NOT NULL,
                start_ms INTEGER NOT NULL,
                end_ms INTEGER NOT NULL,
                source TEXT NOT NULL DEFAULT 'EMBEDDED',
                thumbnail_path TEXT,
                updated_at INTEGER NOT NULL DEFAULT 0,
                UNIQUE(video_uri, chapter_index)
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_video_chapters_uri ON video_chapters(video_uri, chapter_index ASC);")
    }

    private fun ensureVideoSkipSegmentsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS video_skip_segments (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                media_key TEXT NOT NULL,
                segment_type TEXT NOT NULL,
                start_ms INTEGER NOT NULL,
                end_ms INTEGER NOT NULL,
                confidence REAL NOT NULL DEFAULT 0.85,
                source TEXT NOT NULL DEFAULT 'ACOUSTIC_VAD',
                updated_at INTEGER NOT NULL DEFAULT 0,
                UNIQUE(media_key, segment_type, start_ms, end_ms)
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_video_skip_segments_key ON video_skip_segments(media_key, start_ms ASC);")
    }

    private fun ensureVideoBookmarksTable(db: SQLiteDatabase) {
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS video_bookmarks (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    media_store_id INTEGER NOT NULL DEFAULT 0,
                    video_uri TEXT NOT NULL,
                    timestamp_ms INTEGER NOT NULL,
                    note_text TEXT NOT NULL DEFAULT 'Bookmark',
                    created_at INTEGER NOT NULL DEFAULT 0
                );
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_video_bookmarks_uri ON video_bookmarks(video_uri, timestamp_ms ASC);")
        } catch (_: Exception) {}
    }

    private fun ensureBatch2StudyAndVaultTables(db: SQLiteDatabase) {
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS storage_habit_rules (
                    rule_key TEXT PRIMARY KEY,
                    is_enabled INTEGER NOT NULL DEFAULT 1,
                    updated_at INTEGER NOT NULL DEFAULT 0
                );
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS exif_edit_history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    image_id INTEGER NOT NULL,
                    edited_exif_date TEXT NOT NULL DEFAULT '',
                    edited_location TEXT NOT NULL DEFAULT '',
                    updated_at INTEGER NOT NULL DEFAULT 0
                );
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_exif_edit_history_img ON exif_edit_history(image_id);")
        } catch (_: Exception) {}
    }

    private fun ensureBatch3TablesAndColumns(db: SQLiteDatabase) {
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS media_annotations (
                    media_key TEXT PRIMARY KEY,
                    media_id INTEGER NOT NULL DEFAULT 0,
                    is_video INTEGER NOT NULL DEFAULT 0,
                    note_cipher TEXT NOT NULL DEFAULT '',
                    note_search_text TEXT NOT NULL DEFAULT '',
                    audio_path TEXT,
                    audio_duration_ms INTEGER NOT NULL DEFAULT 0,
                    updated_at INTEGER NOT NULL DEFAULT 0
                );
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_annotations_id ON media_annotations(media_id);")
        } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN is_sensitive_doc INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN sensitive_doc_reasons TEXT NOT NULL DEFAULT '';") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN sensitive_boxes_json TEXT NOT NULL DEFAULT '';") } catch (_: Exception) {}
    }

    private fun ensureNotificationsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS app_notifications (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                message TEXT NOT NULL,
                type TEXT NOT NULL,
                timestamp INTEGER NOT NULL DEFAULT 0,
                is_read INTEGER NOT NULL DEFAULT 0,
                target_route TEXT,
                item_count INTEGER NOT NULL DEFAULT 1
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_app_notifications_ts ON app_notifications(timestamp DESC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_app_notifications_unread ON app_notifications(is_read, timestamp DESC);")
    }

    private fun ensureSmartFoldersTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS smart_folders (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                subtitle TEXT NOT NULL DEFAULT '',
                icon_key TEXT NOT NULL DEFAULT 'folder',
                accent_key TEXT NOT NULL DEFAULT 'mint',
                is_system_folder INTEGER NOT NULL DEFAULT 0,
                is_auto_detect INTEGER NOT NULL DEFAULT 1,
                match_labels_csv TEXT NOT NULL DEFAULT '',
                sort_order INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS smart_folder_items (
                folder_id TEXT NOT NULL,
                image_id INTEGER NOT NULL,
                is_manual INTEGER NOT NULL DEFAULT 0,
                added_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (folder_id, image_id),
                FOREIGN KEY (folder_id) REFERENCES smart_folders(id) ON DELETE CASCADE,
                FOREIGN KEY (image_id) REFERENCES images(id) ON DELETE CASCADE
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_smart_folders_sort ON smart_folders(sort_order ASC, created_at ASC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_smart_folder_items_folder ON smart_folder_items(folder_id);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_smart_folder_items_image ON smart_folder_items(image_id);")

        try {
            db.execSQL(
                """
                INSERT OR IGNORE INTO smart_folders
                    (id, name, subtitle, icon_key, accent_key, is_system_folder, is_auto_detect, match_labels_csv, sort_order, created_at, updated_at)
                VALUES
                    ('doc_receipts', 'Receipts & UPI', 'Verified payments & transfers', 'receipt', 'mint', 1, 1, 'UPI|Receipt|Payment|UTR', 0, 0, 0),
                    ('doc_ids', 'IDs & Cards', 'Aadhaar, PAN, Passport & IDs', 'badge', 'sky', 1, 1, 'Aadhaar|PAN|Passport|Identity Card', 1, 0, 0),
                    ('doc_bills', 'Bills & Invoices', 'GST invoices & utility bills', 'bill', 'amber', 1, 1, 'Invoice|GST|Bill|Statement', 2, 0, 0),
                    ('doc_notes', 'Notes & Text', 'Text-dense docs & study notes', 'note', 'lavender', 1, 1, 'Notes|Study|Text|Formula', 3, 0, 0),
                    ('doc_tickets', 'Tickets & Passes', 'PNR, boarding & event passes', 'ticket', 'coral', 1, 1, 'PNR|IRCTC|Ticket|Boarding Pass', 4, 0, 0);
                """.trimIndent()
            )
            // Always enforce is_system_folder = 1 on the 5 built-in Document categories
            db.execSQL(
                "UPDATE smart_folders SET is_system_folder = 1 WHERE id IN ('doc_receipts', 'doc_ids', 'doc_bills', 'doc_notes', 'doc_tickets');"
            )
        } catch (_: Exception) {}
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
        if (oldVersion < 11) {
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN is_duplicate INTEGER NOT NULL DEFAULT 0;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN is_failed INTEGER NOT NULL DEFAULT 0;")
            } catch (_: Exception) {}
            try {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_duplicate ON images(is_duplicate);")
            } catch (_: Exception) {}
            try {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_failed ON images(is_failed);")
            } catch (_: Exception) {}
            try {
                db.execSQL(
                    """
                    UPDATE images
                    SET is_failed = 1
                    WHERE status = 'FAILED'
                       OR id IN (SELECT image_id FROM processing_queue WHERE state = 'FAILED');
                    """.trimIndent()
                )
            } catch (_: Exception) {}
        }
        if (oldVersion < 12) {
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN is_archived INTEGER NOT NULL DEFAULT 0;")
            } catch (_: Exception) {}
            try {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_archived ON images(is_archived);")
            } catch (_: Exception) {}
            try {
                db.execSQL("DROP INDEX IF EXISTS idx_images_active_lookup;")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_active_lookup ON images(is_hidden, is_recycled, is_archived, date_added DESC);")
            } catch (_: Exception) {}
        }
        if (oldVersion < 13) {
            try {
                ensurePeopleTables(db)
            } catch (_: Exception) {}
        }
        if (oldVersion < 14) {
            try {
                db.execSQL("ALTER TABLE people ADD COLUMN avatar_score REAL NOT NULL DEFAULT 0;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE face_scan_history ADD COLUMN scan_version INTEGER NOT NULL DEFAULT 1;")
            } catch (_: Exception) {}
        }
        if (oldVersion < 15) {
            try {
                db.execSQL("ALTER TABLE images ADD COLUMN location_name TEXT;")
            } catch (_: Exception) {}
        }
        if (oldVersion < 16) {
            try {
                db.execSQL("ALTER TABLE collections ADD COLUMN cover_screenshot_id INTEGER;")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE collections ADD COLUMN is_pinned INTEGER NOT NULL DEFAULT 0;")
            } catch (_: Exception) {}
        }
        if (oldVersion < 17) {
            try {
                ensureMomentsTables(db)
            } catch (_: Exception) {}
        }
        if (oldVersion < 18) {
            try {
                ensureVideoProgressTable(db)
            } catch (_: Exception) {}
        }
        if (oldVersion < 19) {
            try {
                ensureNotificationsTable(db)
            } catch (_: Exception) {}
        }
        if (oldVersion < 20) {
            try {
                ensureSmartFoldersTables(db)
            } catch (_: Exception) {}
        }
        if (oldVersion < 21) {
            try {
                db.execSQL("DELETE FROM image_people;")
                db.execSQL("DELETE FROM people;")
                db.execSQL("DELETE FROM face_scan_history;")
            } catch (_: Exception) {}
        }
        if (oldVersion < 22) {
            try {
                ensureGoogleCloudTables(db)
            } catch (_: Exception) {}
        }
        if (oldVersion < 23) {
            try {
                db.execSQL("ALTER TABLE people ADD COLUMN custom_sort_order INTEGER NOT NULL DEFAULT 2147483647;")
            } catch (_: Exception) {}
        }
        if (oldVersion < 24) {
            try {
                ensurePlaceLocationTables(db)
            } catch (_: Exception) {}
        }
        if (oldVersion < 25) {
            try {
                ensureSemanticAndHighPrecisionFaceTables(db)
            } catch (_: Exception) {}
        }
        if (oldVersion < 26) {
            try { db.execSQL("ALTER TABLE people ADD COLUMN custom_feature_media_uri TEXT;") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE people ADD COLUMN hide_from_memories INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        }
        if (oldVersion < 27) {
            try { db.execSQL("ALTER TABLE people ADD COLUMN memory_preference TEXT NOT NULL DEFAULT 'DEFAULT';") } catch (_: Exception) {}
            try {
                db.execSQL("UPDATE people SET memory_preference = 'BLOCKED' WHERE hide_from_memories = 1 AND (memory_preference IS NULL OR memory_preference = 'DEFAULT');")
            } catch (_: Exception) {}
        }
        if (oldVersion < 28) {
            try {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_screenshot_active ON images(is_screenshot, is_hidden, is_recycled, is_archived, date_added DESC);")
                db.execSQL(
                    """
                    UPDATE images SET is_screenshot = CASE
                        WHEN LOWER(COALESCE(original_relative_path, '')) LIKE '%screenshots%'
                          OR REPLACE(LOWER(COALESCE(file_path, '')), '\', '/') LIKE '%/screenshots/%'
                          OR LOWER(COALESCE(filename, '')) LIKE 'screenshot%'
                        THEN 1 ELSE 0
                    END;
                    """.trimIndent()
                )
            } catch (_: Exception) {}
        }
        if (oldVersion < 29) {
            try { db.execSQL("ALTER TABLE moments ADD COLUMN subtitle_date_range TEXT;") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE moments ADD COLUMN layout_style TEXT NOT NULL DEFAULT 'HERO_COLLAGE';") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE moments ADD COLUMN is_shared INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE moments ADD COLUMN share_token TEXT;") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE moments ADD COLUMN auto_add_cluster_ids TEXT NOT NULL DEFAULT '';") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE moments ADD COLUMN notify_new_activity INTEGER NOT NULL DEFAULT 1;") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE moments ADD COLUMN dismissed_activity_banner INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE moments ADD COLUMN members_csv TEXT NOT NULL DEFAULT 'You';") } catch (_: Exception) {}
            try { ensureMomentsTables(db) } catch (_: Exception) {}
        }
        if (oldVersion < 30) {
            ensureVideoMediaColumns(db)
        }
        if (oldVersion < 31) {
            migratePeopleTablesAllowExternalMedia(db)
        }
        if (oldVersion < 32) {
            purgeLegacyTextScreenshotPeopleClusters(db)
        }
        if (oldVersion < 33) {
            ensureSimilarCollectionColumns(db)
        }
        if (oldVersion < 34) {
            ensurePeopleGenderColumns(db)
        }
        if (oldVersion < 35) {
            ensurePoseBucketColumns(db)
        }
        if (oldVersion < 36) {
            ensureCameraExifColumns(db)
        }
        if (oldVersion < 37) {
            ensurePeopleCreatedAtColumns(db)
            try { db.execSQL("UPDATE people SET created_at = updated_at WHERE created_at = 0 AND updated_at > 0;") } catch (_: Exception) {}
            try { db.execSQL("UPDATE cloud_people SET created_at = updated_at WHERE created_at = 0 AND updated_at > 0;") } catch (_: Exception) {}
        }
        if (oldVersion < 38) {
            ensurePreservedPeopleMetadataTable(db)
        }
        if (oldVersion < 39) {
            ensureFaceConfidenceColumns(db)
        }
        if (oldVersion < 40) {
            ensureFaceConfidenceColumns(db)
        }
        if (oldVersion < 41) {
            ensureFaceConfidenceColumns(db)
        }
        if (oldVersion < 42) {
            ensureVideoChaptersTable(db)
        }
        if (oldVersion < 43) {
            ensureVideoSkipSegmentsTable(db)
        }
        if (oldVersion < 44) {
            ensureVideoBookmarksTable(db)
            ensureBatch2StudyAndVaultTables(db)
        }
        if (oldVersion < 45) {
            ensureBatch3TablesAndColumns(db)
        }
        if (oldVersion < 46) {
            ensureEphemeralExpiryColumns(db)
        }
        if (oldVersion < 47) {
            ensureMagicFeaturesV7Columns(db)
        }
        if (oldVersion < 48) {
            ensureSixStageFacePipelineSchema(db)
        }
        if (oldVersion < 49) {
            ensureCurrentUserPersonColumn(db)
        }
        if (oldVersion < 51) {
            ensurePromptHistoryTable(db)
        }
        if (oldVersion < 52) {
            ensureGoogleCloudTables(db)
            migrateCloudMediaSchemaV52(db)
        }
        if (oldVersion < 53) {
            migratePurgeMalformedOcrTagsV53(db)
        }
        if (oldVersion < 54) {
            ensureFaceAdaptiveLearningTables(db)
        }
        if (oldVersion < 55) {
            ensureFaceAdaptiveLearningTables(db)
        }
        if (oldVersion < 56) {
            ensureFaceAdaptiveLearningTables(db)
        }
        if (oldVersion < 57) {
            ensureBlurDetectionColumns(db)
        }
        if (oldVersion < 58) {
            ensureFaceReviewStatusColumns(db)
        }
    }

    /**
     * Explicit lossless v58 migration adding `review_status` (`PENDING`, `VERIFIED`, `NOT_A_PERSON`, `NOT_SURE`)
     * and `reviewed_at` on `image_people` so reviewed/skipped faces drop out of the `Identify & Fix` queue.
     */
    private fun ensureFaceReviewStatusColumns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN review_status TEXT NOT NULL DEFAULT 'PENDING';") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN reviewed_at INTEGER;") } catch (_: Exception) {}
        try {
            db.execSQL("UPDATE image_people SET review_status = 'VERIFIED' WHERE COALESCE(is_user_verified, 0) = 1 AND review_status = 'PENDING';")
        } catch (_: Exception) {}
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_people_review_status ON image_people(review_status, confidence_percent);")
        } catch (_: Exception) {}
    }

    /**
     * Explicit lossless v57 migration adding `sharpness_score` and `is_blurry` columns
     * for the `Blurry Photos` Smart Collection.
     */
    private fun ensureBlurDetectionColumns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE images ADD COLUMN sharpness_score REAL;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN is_blurry INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_blurry ON images(is_blurry, is_recycled, is_hidden);")
        } catch (_: Exception) {}
    }

    /**
     * Explicit lossless v54/v55/v56 migration creating & extending local tables for on-device
     * self-learning face clustering (`face_feedback_pairs` & `person_cluster_profiles`).
     */
    private fun ensureFaceAdaptiveLearningTables(db: SQLiteDatabase) {
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS face_feedback_pairs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    face_id_a TEXT NOT NULL,
                    face_id_b TEXT NOT NULL,
                    cluster_id_a INTEGER NOT NULL,
                    cluster_id_b INTEGER NOT NULL,
                    label TEXT NOT NULL,
                    raw_cosine_similarity REAL NOT NULL,
                    quality_score_a REAL NOT NULL,
                    quality_score_b REAL NOT NULL,
                    reason_tag TEXT NOT NULL DEFAULT '',
                    timestamp INTEGER NOT NULL,
                    pair_hash TEXT NOT NULL DEFAULT '',
                    updated_at INTEGER NOT NULL DEFAULT 0,
                    model_signature TEXT NOT NULL DEFAULT 'GhostFaceNetV2_512D_INT8',
                    source_device_tag TEXT NOT NULL DEFAULT '',
                    is_synced INTEGER NOT NULL DEFAULT 0
                );
                """.trimIndent()
            )
            try { db.execSQL("ALTER TABLE face_feedback_pairs ADD COLUMN pair_hash TEXT NOT NULL DEFAULT '';") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE face_feedback_pairs ADD COLUMN updated_at INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE face_feedback_pairs ADD COLUMN model_signature TEXT NOT NULL DEFAULT 'GhostFaceNetV2_512D_INT8';") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE face_feedback_pairs ADD COLUMN source_device_tag TEXT NOT NULL DEFAULT '';") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE face_feedback_pairs ADD COLUMN is_synced INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_face_feedback_faces ON face_feedback_pairs(face_id_a, face_id_b);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_face_feedback_clusters ON face_feedback_pairs(cluster_id_a, cluster_id_b, label);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_face_feedback_pair_hash ON face_feedback_pairs(pair_hash);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_face_feedback_synced ON face_feedback_pairs(is_synced);")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS person_cluster_profiles (
                    cluster_id INTEGER PRIMARY KEY,
                    prototypes_json TEXT NOT NULL,
                    adaptive_threshold REAL NOT NULL DEFAULT 0.65,
                    updated_at INTEGER NOT NULL,
                    global_model_version INTEGER NOT NULL DEFAULT 1,
                    display_name TEXT,
                    model_signature TEXT NOT NULL DEFAULT 'GhostFaceNetV2_512D_INT8'
                );
                """.trimIndent()
            )
            try { db.execSQL("ALTER TABLE person_cluster_profiles ADD COLUMN global_model_version INTEGER NOT NULL DEFAULT 1;") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE person_cluster_profiles ADD COLUMN display_name TEXT;") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE person_cluster_profiles ADD COLUMN model_signature TEXT NOT NULL DEFAULT 'GhostFaceNetV2_512D_INT8';") } catch (_: Exception) {}
        } catch (_: Exception) {}
    }

    /**
     * Explicit lossless v50/v51 migration creating the `prompt_history` cache table and delta
     * columns (`outfit_prompt`, `background_prompt`, `lighting_prompt`) for live scope toggles.
     */
    private fun ensurePromptHistoryTable(db: SQLiteDatabase) {
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS prompt_history (
                    cache_key TEXT PRIMARY KEY,
                    media_store_id INTEGER NOT NULL DEFAULT 0,
                    image_uri TEXT NOT NULL DEFAULT '',
                    image_hash TEXT NOT NULL DEFAULT '',
                    display_name TEXT NOT NULL DEFAULT '',
                    apply_to_my_photo_prompt TEXT NOT NULL,
                    full_scene_prompt TEXT NOT NULL,
                    style_tags_json TEXT NOT NULL DEFAULT '[]',
                    negative_prompt TEXT NOT NULL DEFAULT '',
                    created_at_ms INTEGER NOT NULL DEFAULT 0,
                    outfit_prompt TEXT NOT NULL DEFAULT '',
                    background_prompt TEXT NOT NULL DEFAULT '',
                    lighting_prompt TEXT NOT NULL DEFAULT ''
                );
                """.trimIndent()
            )
            db.execSQL("ALTER TABLE prompt_history ADD COLUMN outfit_prompt TEXT NOT NULL DEFAULT '';")
        } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE prompt_history ADD COLUMN background_prompt TEXT NOT NULL DEFAULT '';") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE prompt_history ADD COLUMN lighting_prompt TEXT NOT NULL DEFAULT '';") } catch (_: Exception) {}
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_prompt_history_recent ON prompt_history(created_at_ms DESC);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_prompt_history_media ON prompt_history(media_store_id);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_prompt_history_hash ON prompt_history(image_hash);")
        } catch (_: Exception) {}
    }

    /**
     * Explicit lossless v49 migration adding `is_current_user` flag on `people`
     * so at most one face cluster can be pinned to Slot #1 (`My Face` / `Me`).
     */
    private fun ensureCurrentUserPersonColumn(db: SQLiteDatabase) {
        try {
            db.execSQL("ALTER TABLE people ADD COLUMN is_current_user INTEGER NOT NULL DEFAULT 0;")
        } catch (_: Exception) {}
    }

    /**
     * Explicit lossless v48 migration preserving 100% of existing user-named clusters,
     * custom sort orders, and confirmed `image_people` links while adding per-face quality/pose
     * metadata and persistent `rejected_matches` negative ground-truth locks.
     */
    private fun ensureSixStageFacePipelineSchema(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN quality_score REAL NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN yaw_angle REAL NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE image_people ADD COLUMN is_anchor INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS rejected_matches (
                    image_id INTEGER NOT NULL,
                    face_bounds TEXT NOT NULL DEFAULT '',
                    rejected_cluster_id INTEGER NOT NULL,
                    rejected_at INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (image_id, rejected_cluster_id, face_bounds)
                );
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_rejected_matches_img ON rejected_matches(image_id);")
        } catch (_: Exception) {}
    }

    private fun ensureMagicFeaturesV7Columns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE images ADD COLUMN is_emergency_ice INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN authenticity_seal_status TEXT DEFAULT NULL;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN authenticity_seal_signature TEXT DEFAULT NULL;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN authenticity_sealed_sha256 TEXT DEFAULT NULL;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN authenticity_sealed_at_ms INTEGER DEFAULT NULL;") } catch (_: Exception) {}
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_emergency_ice ON images(is_emergency_ice, is_recycled);")
        } catch (_: Exception) {}
    }

    private fun ensureEphemeralExpiryColumns(db: SQLiteDatabase) {
        try { db.execSQL("ALTER TABLE images ADD COLUMN ephemeral_category TEXT DEFAULT NULL;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN auto_expire_enabled INTEGER NOT NULL DEFAULT 0;") } catch (_: Exception) {}
        try { db.execSQL("ALTER TABLE images ADD COLUMN expires_at_timestamp_ms INTEGER DEFAULT NULL;") } catch (_: Exception) {}
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_images_ephemeral_expiry ON images(auto_expire_enabled, expires_at_timestamp_ms);")
        } catch (_: Exception) {}
    }

    private fun purgeLegacyTextScreenshotPeopleClusters(db: SQLiteDatabase) {
        try {
            db.execSQL(
                """
                DELETE FROM image_people
                WHERE person_id IN (
                    SELECT p.person_id
                    FROM people p
                    JOIN image_people ip ON p.person_id = ip.person_id
                    JOIN images i ON ip.image_id = i.id
                    WHERE (p.name IS NULL OR TRIM(p.name) = '')
                    GROUP BY p.person_id
                    HAVING COUNT(*) > 0
                       AND COUNT(*) = SUM(
                           CASE WHEN COALESCE(i.is_screenshot, 0) = 1
                                 AND (LOWER(COALESCE(i.category_id, '')) IN ('receipts','upi','payments','documents','bills','notes','code','tickets')
                                      OR LENGTH(TRIM(COALESCE(i.ocr_text, ''))) >= 60)
                           THEN 1 ELSE 0 END
                       )
                );
                """.trimIndent()
            )
            db.execSQL("DELETE FROM people WHERE person_id NOT IN (SELECT DISTINCT person_id FROM image_people);")
        } catch (_: Exception) {}
    }

    /**
     * Removes restrictive `FOREIGN KEY (image_id) REFERENCES images(id)` constraints from
     * `image_people` and `face_scan_history` so all MediaStore device photos (Camera, WhatsApp,
     * Downloads, etc.) can link to `people` clusters cleanly even before being written to `images`.
     */
    private fun migratePeopleTablesAllowExternalMedia(db: SQLiteDatabase) {
        try {
            db.execSQL("DROP TABLE IF EXISTS image_people_v31;")
            db.execSQL(
                """
                CREATE TABLE image_people_v31 (
                    image_id INTEGER NOT NULL,
                    person_id INTEGER NOT NULL,
                    face_bounds TEXT NOT NULL DEFAULT '',
                    PRIMARY KEY (image_id, person_id),
                    FOREIGN KEY (person_id) REFERENCES people(person_id) ON DELETE CASCADE
                );
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO image_people_v31 (image_id, person_id, face_bounds)
                SELECT ip.image_id, ip.person_id, ip.face_bounds
                FROM image_people ip
                INNER JOIN people p ON p.person_id = ip.person_id;
                """.trimIndent()
            )
            db.execSQL("DROP TABLE IF EXISTS image_people;")
            db.execSQL("ALTER TABLE image_people_v31 RENAME TO image_people;")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_people_person ON image_people(person_id);")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_image_people_image ON image_people(image_id);")
        } catch (_: Exception) {}

        try {
            db.execSQL("DROP TABLE IF EXISTS face_scan_history_v31;")
            db.execSQL(
                """
                CREATE TABLE face_scan_history_v31 (
                    image_id INTEGER PRIMARY KEY,
                    scanned_at INTEGER NOT NULL,
                    scan_version INTEGER NOT NULL DEFAULT 7
                );
                """.trimIndent()
            )
            db.execSQL("DROP TABLE IF EXISTS face_scan_history;")
            db.execSQL("ALTER TABLE face_scan_history_v31 RENAME TO face_scan_history;")
        } catch (_: Exception) {}

        try {
            // Remove any orphaned people rows left by prior FK failures on Camera/WhatsApp images
            db.execSQL("DELETE FROM people WHERE person_id NOT IN (SELECT DISTINCT person_id FROM image_people);")
        } catch (_: Exception) {}
    }

    /**
     * Explicit lossless v52 migration ensuring `is_favorite`, `source_type`, isolated Takeout
     * vault paths, Backblaze B2 object keys, and `b2_vault_accounts` exist across all upgrade paths.
     */
    private fun migrateCloudMediaSchemaV52(db: SQLiteDatabase) {
        migrateCloudMediaAddFavoriteIfMissing(db)
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_cloud_media_source ON cloud_media(owner_sub_id, source_type, is_recycled);")
        } catch (_: Exception) {}
    }

    /**
     * Explicit lossless v53 migration purging malformed/garbled OCR fragments (e.g., `#--t`,
     * `#-ath`, `#-crasen`, `#-derndeit`, `#-v585vevo`) from `analysis_metadata` and `search_fts`
     * while preserving 100% of clean semantic and user-created tags.
     */
    private fun migratePurgeMalformedOcrTagsV53(db: SQLiteDatabase) {
        val updates = mutableListOf<Pair<Long, List<String>>>()
        try {
            db.rawQuery(
                "SELECT image_id, tags_csv FROM analysis_metadata WHERE tags_csv IS NOT NULL AND tags_csv != ''",
                null
            ).use { cursor ->
                val idIdx = cursor.getColumnIndex("image_id")
                val csvIdx = cursor.getColumnIndex("tags_csv")
                while (cursor.moveToNext()) {
                    if (idIdx < 0 || csvIdx < 0) continue
                    val imageId = cursor.getLong(idIdx)
                    val csv = cursor.getString(csvIdx).orEmpty()
                    val rawTokens = csv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    val cleanTokens = com.example.photo.engine.intelligence.OcrTagCleaner.sanitizeTags(
                        rawTags = rawTokens,
                        limit = 15
                    )
                    if (cleanTokens != rawTokens) {
                        updates += imageId to cleanTokens
                    }
                }
            }
        } catch (_: Exception) {}

        if (updates.isNotEmpty()) {
            db.beginTransaction()
            try {
                for ((imageId, cleanTokens) in updates) {
                    val cleanCsv = cleanTokens.joinToString(",")
                    val cleanFts = cleanTokens.joinToString(" ")
                    db.execSQL(
                        "UPDATE analysis_metadata SET tags_csv = ? WHERE image_id = ?",
                        arrayOf(cleanCsv, imageId.toString())
                    )
                    try {
                        db.execSQL(
                            "UPDATE search_fts SET tags = ? WHERE image_id = ?",
                            arrayOf(cleanFts, imageId.toString())
                        )
                    } catch (_: Exception) {}
                }
                db.setTransactionSuccessful()
            } catch (_: Exception) {
            } finally {
                try { db.endTransaction() } catch (_: Exception) {}
            }
        }
    }

    companion object {
        const val DATABASE_NAME = "screenshot_intelligence.db"
        const val DATABASE_VERSION = 58

        /**
         * Idempotent PRAGMA-guarded migration that heals legacy `cloud_media` tables missing
         * `is_favorite` (resolving `SQLiteException: no such column: is_favorite`) and appends
         * B2/Takeout v52 metadata columns without dropping or overwriting user rows.
         */
        fun migrateCloudMediaAddFavoriteIfMissing(db: SQLiteDatabase) {
            val existingColumns = mutableSetOf<String>()
            try {
                db.rawQuery("PRAGMA table_info('cloud_media');", null).use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            existingColumns += cursor.getString(nameIdx).lowercase()
                        }
                    }
                }
            } catch (_: Exception) {
                return
            }
            if (existingColumns.isEmpty()) return

            val additions = listOf(
                "is_favorite" to "ALTER TABLE cloud_media ADD COLUMN is_favorite INTEGER NOT NULL DEFAULT 0;",
                "face_scanned" to "ALTER TABLE cloud_media ADD COLUMN face_scanned INTEGER NOT NULL DEFAULT 0;",
                "source_type" to "ALTER TABLE cloud_media ADD COLUMN source_type TEXT NOT NULL DEFAULT 'GOOGLE_PICKER';",
                "local_vault_path" to "ALTER TABLE cloud_media ADD COLUMN local_vault_path TEXT NOT NULL DEFAULT '';",
                "b2_object_key" to "ALTER TABLE cloud_media ADD COLUMN b2_object_key TEXT NOT NULL DEFAULT '';",
                "thumb_object_key" to "ALTER TABLE cloud_media ADD COLUMN thumb_object_key TEXT NOT NULL DEFAULT '';",
                "sha256_hash" to "ALTER TABLE cloud_media ADD COLUMN sha256_hash TEXT NOT NULL DEFAULT '';",
                "is_encrypted" to "ALTER TABLE cloud_media ADD COLUMN is_encrypted INTEGER NOT NULL DEFAULT 0;",
                "size_bytes" to "ALTER TABLE cloud_media ADD COLUMN size_bytes INTEGER NOT NULL DEFAULT 0;"
            )
            for ((colName, sql) in additions) {
                if (colName !in existingColumns) {
                    try {
                        db.execSQL(sql)
                    } catch (_: Exception) {}
                }
            }
        }

        @Volatile
        private var instance: PhotoDatabaseHelper? = null

        fun getInstance(context: Context): PhotoDatabaseHelper =
            instance ?: synchronized(this) {
                instance ?: PhotoDatabaseHelper(context.applicationContext).also { instance = it }
            }
    }
}
