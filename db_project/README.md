# DBMS Project — MS1 + MS2

## 📁 Project Structure

```
MS1 Sample Solution/
│
├── src/                            ← MAIN SOURCE CODE
│   └── DBMS/
│       ├── DBApp.java              ← All MS1 + MS2 methods (entry point)
│       ├── Table.java              ← Table model (trace, indexed columns)
│       ├── Page.java               ← Page model (fixed-size record storage)
│       ├── FileManager.java        ← Disk I/O: tables, pages, bitmap indexes
│       └── BitmapIndex.java        ← NEW (MS2): bitmap index data structure
│
├── tests/
│   ├── ms1/                        ← MS1 Tests (empty — MS1 had no separate test file)
│   └── ms2/                        ← MS2 Tests (all test files here)
│       ├── DBAppTestsMS2.java      ← Main MS2 JUnit test class
│       ├── MS2_Tests_01.java       ← Validation: sound tables
│       ├── MS2_Tests_02.java       ← Validation: sound tables (more cases)
│       ├── MS2_Tests_03.java       ← Validation: affected (pages deleted)
│       ├── MS2_Tests_04.java       ← Validation: affected (more cases)
│       ├── MS2_Tests_05.java       ← Recovery tests
│       ├── MS2_Tests_06.java       ← Recovery tests (more cases)
│       ├── MS2_Tests_07.java       ← selectIndex: no index (linear scan)
│       ├── MS2_Tests_08.java       ← selectIndex: some columns indexed
│       ├── MS2_Tests_09.java       ← selectIndex: all columns indexed
│       ├── MS2_Tests_10.java       ← Bitmap index creation + getValueBits
│       └── MS2_Tests_11.java       ← selectIndex trace assertions
│
├── ms2/                            ← Reference copy of MS2 FileManager (original)
│   └── FileManager.java
│
├── bin/                            ← Compiled .class files (Eclipse auto-generates)
├── .classpath                      ← Eclipse build config
├── .project                        ← Eclipse project config
├── context.md                      ← MS2 design specification
└── README.md                       ← This file
```

---

## 🚀 What Each Milestone Adds

### MS1 (base implementation)
| Method | Description |
|--------|-------------|
| `createTable(name, cols[])` | Creates a new empty table on disk |
| `insert(name, record[])` | Inserts a record (auto page management) |
| `select(name)` | Returns all records |
| `select(name, page, record)` | Returns record at page + position |
| `select(name, cols[], vals[])` | Conditional linear scan |
| `getFullTrace(name)` | Returns full operation history |
| `getLastTrace(name)` | Returns last operation log entry |

### MS2 (new features)
| Method | Description |
|--------|-------------|
| `createBitMapIndex(name, col)` | Builds bitmap index on a column |
| `getValueBits(name, col, val)` | Returns bitstring for a value |
| `selectIndex(name, cols[], vals[])` | Smart select using bitmap indexes |
| `validateRecords(name)` | Detects missing pages, returns missing records |
| `recoverRecords(name, missing)` | Restores records to original page positions |

---

## ⚙️ Running Tests in Eclipse

1. Right-click on project → **Refresh** (to pick up new folder structure)
2. Right-click any test class in `tests/ms2/` → **Run As → JUnit Test**

### Test Files:
| File | What it tests |
|------|--------------|
| `DBAppTestsMS2` | Core MS2 features (bitmap, validate, recover, selectIndex) |
| `MS2_Tests_01–06` | Validation + Recovery |
| `MS2_Tests_07–11` | selectIndex (all 4 cases) + trace format |

---

## 🔑 Key MS2 Design Notes

### Bitmap Index
- Stored as `HashMap<value, bitstring>` in `BitmapIndex.java`  
- Saved as `<colName>.db` in the table's directory  
- **Updated on every insert** after index creation (appends bit to each bitmap)

### Validation
- Parses insertion trace to know ALL records ever inserted  
- Checks which pages are missing from disk  
- Returns list of records from missing pages  

### Recovery  
- Determines which page each missing record originally belonged to (by index ÷ pageSize)  
- Rebuilds the **full page** at its **original position** (not appended at end)  

### selectIndex — 4 Cases
| Condition | Strategy | Trace includes |
|-----------|----------|---------------|
| All cols indexed | Bitmap AND → fetch records | `Indexed columns:` only |
| Some cols indexed | Bitmap AND → linear filter | `Indexed columns:` + `Non Indexed:` |
| No cols indexed | Full linear scan | `Non Indexed:` only |
