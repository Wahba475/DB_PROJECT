package DBMS;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

public class DBApp
{
    public static int dataPageSize = 2;

    // =========================================================================
    // MS1 Methods
    // =========================================================================

    public static void createTable(String tableName, String[] columnsNames)
    {
        Table t = new Table(tableName, columnsNames);
        FileManager.storeTable(tableName, t);
    }

    public static void insert(String tableName, String[] record)
    {
        Table t = FileManager.loadTable(tableName);
        t.insert(record);

        // After insertion, update any existing bitmap indexes
        updateIndexesOnInsert(t, tableName, record);

        FileManager.storeTable(tableName, t);
    }

    public static ArrayList<String[]> select(String tableName)
    {
        Table t = FileManager.loadTable(tableName);
        ArrayList<String[]> res = t.select();
        FileManager.storeTable(tableName, t);
        return res;
    }

    public static ArrayList<String[]> select(String tableName, int pageNumber, int recordNumber)
    {
        Table t = FileManager.loadTable(tableName);
        ArrayList<String[]> res = t.select(pageNumber, recordNumber);
        FileManager.storeTable(tableName, t);
        return res;
    }

    public static ArrayList<String[]> select(String tableName, String[] cols, String[] vals)
    {
        Table t = FileManager.loadTable(tableName);
        ArrayList<String[]> res = t.select(cols, vals);
        FileManager.storeTable(tableName, t);
        return res;
    }

    public static String getFullTrace(String tableName)
    {
        Table t = FileManager.loadTable(tableName);
        return t.getFullTrace();
    }

    public static String getLastTrace(String tableName)
    {
        Table t = FileManager.loadTable(tableName);
        return t.getLastTrace();
    }

    // =========================================================================
    // MS2 Methods
    // =========================================================================

    /**
     * Creates a bitmap index on the given column of the given table.
     * Scans all pages, builds value->bitstring mapping, and saves index to disk.
     * Trace: "Index created for column: colName, execution time (mil):X"
     */
    public static void createBitMapIndex(String tableName, String colName)
    {
        long startTime = System.currentTimeMillis();
        Table t = FileManager.loadTable(tableName);

        int colIdx = t.getColIndex(colName);
        if (colIdx < 0) return; // column not found

        BitmapIndex bitmapIndex = new BitmapIndex();

        // Scan all pages in order
        int pageCount = t.getPageCount();
        for (int i = 0; i < pageCount; i++)
        {
            Page p = FileManager.loadTablePage(tableName, i);
            if (p == null) continue;
            ArrayList<String[]> records = p.select();
            for (String[] record : records)
            {
                bitmapIndex.addRecord(record[colIdx]);
            }
        }

        // Save the index
        FileManager.storeTableIndex(tableName, colName, bitmapIndex);

        // Mark the column as indexed in the table and add trace
        t.addIndexedColumn(colName);
        long stopTime = System.currentTimeMillis();
        t.addTrace("Index created for column: " + colName + ", execution time (mil):" + (stopTime - startTime));
        FileManager.storeTable(tableName, t);
    }

    /**
     * Retrieves the bitstring for a specific value in a bitmap index.
     * Returns a string of zeros if the value is not present.
     */
    public static String getValueBits(String tableName, String colName, String value)
    {
        BitmapIndex bitmapIndex = FileManager.loadTableIndex(tableName, colName);
        if (bitmapIndex == null) return "";
        return bitmapIndex.getBits(value);
    }

    /**
     * Update all bitmap indexes after an insert.
     * Must be called before storeTable.
     */
    private static void updateIndexesOnInsert(Table t, String tableName, String[] record)
    {
        ArrayList<String> indexedCols = t.getIndexedColumns();
        if (indexedCols == null || indexedCols.isEmpty()) return;

        String[] colNames = t.getColumnsNames();

        for (String colName : indexedCols)
        {
            BitmapIndex bitmapIndex = FileManager.loadTableIndex(tableName, colName);
            if (bitmapIndex == null) continue;

            // Find column index
            int colIdx = -1;
            for (int i = 0; i < colNames.length; i++)
            {
                if (colNames[i].equals(colName))
                {
                    colIdx = i;
                    break;
                }
            }
            if (colIdx < 0) continue;

            String value = record[colIdx];
            bitmapIndex.addRecord(value);
            FileManager.storeTableIndex(tableName, colName, bitmapIndex);
        }
    }

    /**
     * Indexed selection supporting all cases.
     *
     * Trace format (from spec):
     * All indexed:
     *   "Select index condition:[cols]->[vals], Indexed columns: [sorted-indexed], Indexed selection count: X, Final count: Y, execution time (mil):Z"
     * Some indexed:
     *   "Select index condition:[cols]->[vals], Indexed columns: [sorted-indexed], Indexed selection count: X, Non Indexed: [sorted-non-indexed], Final count: Y, execution time (mil):Z"
     * None indexed:
     *   "Select index condition:[cols]->[vals], Non Indexed: [sorted-non-indexed], Final count: Y, execution time (mil):Z"
     */
    public static ArrayList<String[]> selectIndex(String tableName, String[] cols, String[] vals)
    {
        long startTime = System.currentTimeMillis();
        Table t = FileManager.loadTable(tableName);

        // Separate indexed and non-indexed columns (preserving input order for tracking)
        ArrayList<String> indexedColsList = new ArrayList<String>();
        ArrayList<String> indexedValsList = new ArrayList<String>();
        ArrayList<String> nonIndexedColsList = new ArrayList<String>();
        ArrayList<String> nonIndexedValsList = new ArrayList<String>();

        for (int i = 0; i < cols.length; i++)
        {
            if (t.isIndexed(cols[i]))
            {
                indexedColsList.add(cols[i]);
                indexedValsList.add(vals[i]);
            }
            else
            {
                nonIndexedColsList.add(cols[i]);
                nonIndexedValsList.add(vals[i]);
            }
        }

        // Sorted copies for trace output
        ArrayList<String> sortedIndexedCols = new ArrayList<String>(indexedColsList);
        Collections.sort(sortedIndexedCols);

        ArrayList<String> sortedNonIndexedCols = new ArrayList<String>(nonIndexedColsList);
        Collections.sort(sortedNonIndexedCols);

        ArrayList<String[]> result;
        String traceEntry;

        boolean allIndexed = (indexedColsList.size() == cols.length);
        boolean noneIndexed = indexedColsList.isEmpty();

        if (noneIndexed)
        {
            // Case: No indexed columns - full linear scan
            result = linearScan(t, tableName, cols, vals);
            long stopTime = System.currentTimeMillis();

            // Trace: "Select index condition:[cols]->[vals], Non Indexed: [sorted-cols], Final count: Y, execution time (mil):Z"
            traceEntry = "Select index condition:" + Arrays.toString(cols)
                    + "->" + Arrays.toString(vals)
                    + ", Non Indexed: " + sortedNonIndexedCols.toString()
                    + ", Final count: " + result.size()
                    + ", execution time (mil):" + (stopTime - startTime);
        }
        else if (allIndexed)
        {
            // Case: All indexed - use bitmap AND
            result = bitmapSelect(t, tableName, indexedColsList, indexedValsList, null, null);
            int indexedSelectionCount = result.size();
            long stopTime = System.currentTimeMillis();

            // Trace: "Select index condition:[cols]->[vals], Indexed columns: [sorted-indexed], Indexed selection count: X, Final count: Y, execution time (mil):Z"
            traceEntry = "Select index condition:" + Arrays.toString(cols)
                    + "->" + Arrays.toString(vals)
                    + ", Indexed columns: " + sortedIndexedCols.toString()
                    + ", Indexed selection count: " + indexedSelectionCount
                    + ", Final count: " + result.size()
                    + ", execution time (mil):" + (stopTime - startTime);
        }
        else
        {
            // Case: Some indexed - bitmap AND for indexed, then linear filter for non-indexed
            result = bitmapSelect(t, tableName, indexedColsList, indexedValsList,
                    nonIndexedColsList.toArray(new String[0]),
                    nonIndexedValsList.toArray(new String[0]));

            // Indexed selection count = count after bitmap step (before linear filter)
            // We re-run the bitmap step to get this count
            ArrayList<String[]> bitmapOnly = bitmapSelect(t, tableName, indexedColsList, indexedValsList, null, null);
            int indexedSelectionCount = bitmapOnly.size();

            long stopTime = System.currentTimeMillis();

            // Trace: "Select index condition:[cols]->[vals], Indexed columns: [sorted-indexed], Indexed selection count: X, Non Indexed: [sorted-non-indexed], Final count: Y, execution time (mil):Z"
            traceEntry = "Select index condition:" + Arrays.toString(cols)
                    + "->" + Arrays.toString(vals)
                    + ", Indexed columns: " + sortedIndexedCols.toString()
                    + ", Indexed selection count: " + indexedSelectionCount
                    + ", Non Indexed: " + sortedNonIndexedCols.toString()
                    + ", Final count: " + result.size()
                    + ", execution time (mil):" + (stopTime - startTime);
        }

        t.addTrace(traceEntry);
        FileManager.storeTable(tableName, t);
        return result;
    }

    /**
     * Bitmap-based select: ANDs bitmaps for indexed columns, fetches candidates,
     * then applies linear filter for non-indexed columns.
     */
    private static ArrayList<String[]> bitmapSelect(
            Table t, String tableName,
            ArrayList<String> indexedCols, ArrayList<String> indexedVals,
            String[] linearCols, String[] linearVals)
    {
        // Build combined bitmap via AND
        String combinedBits = null;

        for (int i = 0; i < indexedCols.size(); i++)
        {
            BitmapIndex bitmapIndex = FileManager.loadTableIndex(tableName, indexedCols.get(i));
            if (bitmapIndex == null) continue;

            String bits = bitmapIndex.getBits(indexedVals.get(i));

            if (combinedBits == null)
            {
                combinedBits = bits;
            }
            else
            {
                combinedBits = BitmapIndex.bitwiseAnd(combinedBits, bits);
            }
        }

        if (combinedBits == null || combinedBits.isEmpty())
        {
            return new ArrayList<String[]>();
        }

        // Build condition array for linear filtering (if needed)
        String[] linearCond = null;
        if (linearCols != null && linearCols.length > 0)
        {
            String[] allColNames = t.getColumnsNames();
            linearCond = new String[allColNames.length];
            for (int i = 0; i < allColNames.length; i++)
            {
                for (int j = 0; j < linearCols.length; j++)
                {
                    if (allColNames[i].equals(linearCols[j]))
                    {
                        linearCond[i] = linearVals[j];
                    }
                }
            }
        }

        // Iterate through bits and fetch matching records
        ArrayList<String[]> result = new ArrayList<String[]>();
        int bitIndex = 0;

        int pageCount = t.getPageCount();
        for (int i = 0; i < pageCount; i++)
        {
            Page p = FileManager.loadTablePage(tableName, i);
            if (p == null)
            {
                // Skip missing pages - advance bit index by dataPageSize
                bitIndex += dataPageSize;
                continue;
            }

            ArrayList<String[]> records = p.select();
            for (int r = 0; r < records.size(); r++)
            {
                if (bitIndex < combinedBits.length() && combinedBits.charAt(bitIndex) == '1')
                {
                    String[] record = records.get(r);
                    // Apply linear filter if needed
                    if (linearCond == null || matchesCond(record, linearCond))
                    {
                        result.add(record);
                    }
                }
                bitIndex++;
            }
        }

        return result;
    }

    /**
     * Full linear scan with conditions.
     */
    private static ArrayList<String[]> linearScan(Table t, String tableName,
            String[] cols, String[] vals)
    {
        String[] allColNames = t.getColumnsNames();
        String[] cond = new String[allColNames.length];
        for (int i = 0; i < allColNames.length; i++)
        {
            for (int j = 0; j < cols.length; j++)
            {
                if (allColNames[i].equals(cols[j]))
                {
                    cond[i] = vals[j];
                }
            }
        }

        ArrayList<String[]> result = new ArrayList<String[]>();
        int pageCount = t.getPageCount();
        for (int i = 0; i < pageCount; i++)
        {
            Page p = FileManager.loadTablePage(tableName, i);
            if (p == null) continue;
            result.addAll(p.select(cond));
        }
        return result;
    }

    /**
     * Check if a record matches a condition array (null entries are wildcards).
     */
    private static boolean matchesCond(String[] record, String[] cond)
    {
        for (int i = 0; i < cond.length; i++)
        {
            if (cond[i] != null && !cond[i].equals(record[i]))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Validates the table by detecting missing pages.
     * Returns list of records from missing pages.
     * Trace: "Validating records: X records missing."
     */
    public static ArrayList<String[]> validateRecords(String tableName)
    {
        Table t = FileManager.loadTable(tableName);

        int pageCount = t.getPageCount();
        ArrayList<String[]> missingList = new ArrayList<String[]>();

        // Get all records in order from the trace
        ArrayList<String[]> allRecordsInOrder = getInsertedRecordsFromTrace(t);

        // Check which pages are missing
        for (int i = 0; i < pageCount; i++)
        {
            Page p = FileManager.loadTablePage(tableName, i);
            if (p == null)
            {
                // This page is missing - figure out which records belong to it
                int startRecord = i * dataPageSize;
                int endRecord = Math.min(startRecord + dataPageSize, allRecordsInOrder.size());
                for (int j = startRecord; j < endRecord; j++)
                {
                    missingList.add(allRecordsInOrder.get(j));
                }
            }
        }

        // Update trace - exact format from spec: "Validating records: X records missing."
        t.addTrace("Validating records: " + missingList.size() + " records missing.");
        FileManager.storeTable(tableName, t);

        return missingList;
    }

    /**
     * Recovers missing records by restoring them to their original page positions.
     * Trace: "Recovering X records in pages: [p1, p2, ...]."
     */
    public static void recoverRecords(String tableName, ArrayList<String[]> missing)
    {
        Table t = FileManager.loadTable(tableName);

        if (missing == null || missing.isEmpty())
        {
            t.addTrace("Recovering 0 records in pages: [].");
            FileManager.storeTable(tableName, t);
            return;
        }

        // Get all records in order from the trace
        ArrayList<String[]> allRecords = getInsertedRecordsFromTrace(t);

        // Map pageNumber -> ordered list of records to put on that page
        java.util.TreeMap<Integer, ArrayList<String[]>> pageToRecords =
                new java.util.TreeMap<Integer, ArrayList<String[]>>();

        // Track which allRecords indices have been matched (to handle duplicate values)
        boolean[] matched = new boolean[allRecords.size()];

        for (String[] missingRec : missing)
        {
            // Find first unmatched record in allRecords that equals missingRec
            for (int idx = 0; idx < allRecords.size(); idx++)
            {
                if (!matched[idx] && Arrays.equals(missingRec, allRecords.get(idx)))
                {
                    matched[idx] = true;
                    int pageNum = idx / dataPageSize;
                    if (!pageToRecords.containsKey(pageNum))
                    {
                        pageToRecords.put(pageNum, new ArrayList<String[]>());
                    }
                    pageToRecords.get(pageNum).add(allRecords.get(idx));
                    break;
                }
            }
        }

        // Recover each missing page in page order
        ArrayList<Integer> recoveredPages = new ArrayList<Integer>();
        for (java.util.Map.Entry<Integer, ArrayList<String[]>> entry : pageToRecords.entrySet())
        {
            int pageNum = entry.getKey();

            // Only restore if page is actually missing
            Page existingPage = FileManager.loadTablePage(tableName, pageNum);
            if (existingPage == null)
            {
                // Rebuild the full page from allRecords
                Page newPage = new Page();
                int startIdx = pageNum * dataPageSize;
                int endIdx = Math.min(startIdx + dataPageSize, allRecords.size());
                for (int i = startIdx; i < endIdx; i++)
                {
                    newPage.insert(allRecords.get(i));
                }
                FileManager.storeTablePage(tableName, pageNum, newPage);
                recoveredPages.add(pageNum);
            }
        }

        // Add recovery trace - exact format from spec: "Recovering X records in pages: [p1, p2, ...]."
        t.addTrace("Recovering " + missing.size() + " records in pages: " + recoveredPages + ".");
        FileManager.storeTable(tableName, t);
    }

    /**
     * Parse the insertion trace to reconstruct all records in insertion order.
     * Trace entries look like: "Inserted: [val1, val2, ...], at page number:N, execution time (mil):X"
     */
    private static ArrayList<String[]> getInsertedRecordsFromTrace(Table t)
    {
        ArrayList<String[]> records = new ArrayList<String[]>();

        String fullTrace = t.getFullTrace();
        String[] lines = fullTrace.split("\n");

        for (String line : lines)
        {
            line = line.trim();
            if (line.startsWith("Inserted:"))
            {
                // Format: "Inserted: [val1, val2, ...], at page number:N, execution time (mil):X"
                // Extract the array part: between first '[' and first ']'
                int start = line.indexOf('[');
                int end = line.indexOf(']');
                if (start < 0 || end < 0) continue;

                String arrayStr = line.substring(start + 1, end);
                // Split by ", "
                String[] parts = arrayStr.split(", ");
                // Trim each part
                for (int i = 0; i < parts.length; i++)
                {
                    parts[i] = parts[i].trim();
                }
                records.add(parts);
            }
        }

        return records;
    }

    // =========================================================================
    // Main (demo, kept for compatibility)
    // =========================================================================

    public static void main(String[] args) throws IOException
    {
        FileManager.reset();
        String[] cols = {"id", "name", "major", "semester", "gpa"};
        createTable("student", cols);
        String[] r1 = {"1", "stud1", "CS", "5", "0.9"};
        insert("student", r1);
        String[] r2 = {"2", "stud2", "BI", "7", "1.2"};
        insert("student", r2);
        String[] r3 = {"3", "stud3", "CS", "2", "2.4"};
        insert("student", r3);
        createBitMapIndex("student", "gpa");
        createBitMapIndex("student", "major");
        System.out.println("Bitmap of the value of CS from the major index: " + getValueBits("student", "major", "CS"));
        System.out.println("Bitmap of the value of 1.2 from the gpa index: " + getValueBits("student", "gpa", "1.2"));

        String[] r4 = {"4", "stud4", "CS", "9", "1.2"};
        insert("student", r4);
        String[] r5 = {"5", "stud5", "BI", "4", "3.5"};
        insert("student", r5);
        System.out.println("After new insertions:");
        System.out.println("Bitmap of the value of CS from the major index: " + getValueBits("student", "major", "CS"));
        System.out.println("Bitmap of the value of 1.2 from the gpa index: " + getValueBits("student", "gpa", "1.2"));

        ArrayList<String[]> result1 = selectIndex("student", new String[]{"major", "gpa"}, new String[]{"CS", "1.2"});
        for (String[] array : result1)
        {
            for (String str : array) System.out.print(str + " ");
            System.out.println();
        }
        System.out.println("Last trace: " + getLastTrace("student"));
        System.out.println(getFullTrace("student"));
        FileManager.reset();
    }
}
