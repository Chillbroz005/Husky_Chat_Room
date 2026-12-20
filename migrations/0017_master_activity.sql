-- Room-scoped private audit entries expire with their room.
CREATE TABLE IF NOT EXISTS master_activity (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  room_id TEXT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
  text TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS master_activity_room ON master_activity(room_id,id);
