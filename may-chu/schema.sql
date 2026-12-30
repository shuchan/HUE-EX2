CREATE TABLE IF NOT EXISTS reports (
  id INTEGER PRIMARY KEY,
  day TEXT NOT NULL,
  v INTEGER NOT NULL,
  sw TEXT NOT NULL,
  body TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS reports_day ON reports (day);
-- Lượt mở trang web: chỉ có tổng số mỗi ngày theo nguồn, không có từng lượt.
CREATE TABLE IF NOT EXISTS visits (
  day TEXT NOT NULL,
  source TEXT NOT NULL,
  n INTEGER NOT NULL,
  PRIMARY KEY (day, source)
);
