# DBMS MS2 Context

## Overview
This project extends a basic DBMS implemented in MS1 by adding indexing and recovery mechanisms.

The system stores tables as:
- Pages on disk (0.db, 1.db, ...)
- Table metadata (student.db)
- Trace logs

---

## Core Architecture

### Table
- Contains multiple pages
- Each page stores multiple records

### Record
- Stored as String[]
- Ordered insertion across pages

---

## New Components in MS2

---

# 1. Bitmap Index

## Concept
A bitmap index maps:
value → bitstring

Each bit represents whether a record at a position matches the value.

Example:
Records:
[CS, BI, CS, CS, BI]

Bitmap:
CS → 10110
BI → 01001

---

## Responsibilities

- Build index from existing data
- Update index after each insert
- Save/load index from disk

---

## Storage

Index is stored using:
FileManager.storeTableIndex()

File name:
<column>.db

---

# 2. Index Creation

Function:
createBitMapIndex(tableName, colName)

Steps:
1. Load all pages
2. Iterate records in order
3. Build value → bitmap mapping
4. Save index

---

# 3. Index Update on Insert

When inserting:
1. Insert record into table
2. For each indexed column:
   - Append '0' to all existing bitmaps
   - Set last bit = 1 for matching value
   - If new value → create new bitmap

---

# 4. Selection Using Index

Function:
selectIndex(tableName, cols, vals)

Cases:

## Case 1: All columns indexed
- Get bitmap for each condition
- Perform AND operation
- Extract matching records

## Case 2: One column indexed
- Use index → get candidates
- Apply linear filtering

## Case 3: Some indexed
- Combine indexed columns via AND
- Apply linear filtering for remaining columns

## Case 4: No index
- Full linear scan

---

# 5. Bitwise AND

Used to combine conditions:
10110
AND
10010
=
10010

---

# 6. Record Retrieval

After getting final bitmap:
- Iterate bits
- For each '1':
  - fetch corresponding record

---

# 7. Validation (validateRecords)

Goal:
Detect missing records due to deleted pages

Steps:
1. Read trace
2. Identify expected records
3. Compare with actual pages
4. Return missing records

---

# 8. Recovery (recoverRecords)

Goal:
Restore missing records to original positions

Steps:
1. Identify missing pages
2. Recreate pages
3. Insert records in correct order
4. Save pages
5. Update trace

---

# 9. Trace Updates

Every operation must update trace:
- Index creation
- Insert (with index update)
- Selection
- Validation
- Recovery

---

# Important Constraints

- DO NOT change method signatures
- DO NOT modify FileManager
- MUST preserve record order
- MUST update index on insert
- Recovery must restore original positions

---

# Performance Goals

- Index lookup faster than linear scan
- Efficient bitmap operations
- Minimal disk access

---

# Developer Notes

- Bitmaps can be stored as strings
- Maintain consistent record ordering
- Ensure synchronization between table and index

---