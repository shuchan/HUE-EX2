CREATE TABLE IF NOT EXISTS reports (
  id INTEGER PRIMARY KEY,
  day TEXT NOT NULL,
  v INTEGER NOT NULL,
  sw TEXT NOT NULL,
  body TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS reports_day ON reports (day);
-- Trang web: chỉ có tổng số mỗi ngày, không có từng lượt. kind: nguon, noi (thành phố), may (loại máy), tai (bấm tải).
CREATE TABLE IF NOT EXISTS web (
  day TEXT NOT NULL,
  kind TEXT NOT NULL,
  key TEXT NOT NULL,
  n INTEGER NOT NULL,
  PRIMARY KEY (day, kind, key)
);
