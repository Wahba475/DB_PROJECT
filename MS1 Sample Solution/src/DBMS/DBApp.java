package DBMS;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;

public class DBApp
{
    static int dataPageSize = 2;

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
        String res = t.getFullTrace();
        return res;
    }

    public static String getLastTrace(String tableName)
    {
        Table t = FileManager.loadTable(tableName);
        String res = t.getLastTrace();
        return res;
    }

    // =========================================================================
    // MS2 Methods
    // =========================================================================

    /**
     * Creates a bitmap index on the given column of the given table.
     * Scans all pages, builds value->bitstring mapping, and saves index to disk.
     */
    public static void createBitMapIndex(String tableName, String colName)
    {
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

        // Mark the column as indexed in the table
        t.addIndexedColumn(colName);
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
     * Indexed selection supporting 4 cases:
     * Case 1: All condition columns are indexed -> use bitmap AND, then fetch records
     * Case 2/3: Some condition columns are indexed -> use bitmap AND for indexed, then linear filter
     * Case 4: No condition columns are indexed -> full linear scan
     */
    public static ArrayList<String[]> selectIndex(String tableName, String[] cols, String[] vals)
    {
        Table t = FileManager.loadTable(tableName);

        // Separate indexed and non-indexed columns
        ArrayList<String> indexedCols = new ArrayList<String>();
        ArrayList<String> nonIndexedCols = new ArrayList<String>();
        ArrayList<String> indexedVals = new ArrayList<String>();
        ArrayList<String> nonIndexedVals = new ArrayList<String>();

        for (int i = 0; i < cols.length; i++)
        {
            if (t.isIndexed(cols[i]))
            {
                indexedCols.add(cols[i]);
                indexedVals.add(vals[i]);
            }
            else
            {
                nonIndexedCols.add(cols[i]);
                nonIndexedVals.add(vals[i]);
            }
        }

        ArrayList<String[]> result;

        boolean allIndexed = (indexedCols.size() == cols.length);
        boolean noneIndexed = indexedCols.isEmpty();

        if (noneIndexed)
        {
            // Case 4: Full linear scan
            result = linearScan(t, tableName, cols, vals);
            // Trace: NO "Indexed columns:", YES "Non Indexed:"
            String traceEntry = "Select index, Non Indexed: " + Arrays.toString(cols)
                    + ", Final count: " + result.size();
            t.addTrace(traceEntry);
        }
        else if (allIndexed)
        {
            // Case 1: All indexed - use bitmap AND, NO "Non Indexed:"
            result = bitmapSelect(t, tableName, indexedCols, indexedVals, null, null);
            // Tests do Arrays.sort(ConditionColumns) then check trace contains sorted array
            String[] sortedCols = cols.clone();
            java.util.Arrays.sort(sortedCols);
            String traceEntry = "Select index, Indexed columns: " + Arrays.toString(sortedCols)
                    + ", Final count: " + result.size();
            t.addTrace(traceEntry);
        }
        else
        {
            // Case 2/3: Some indexed - bitmap AND for indexed, then linear filter
            result = bitmapSelect(t, tableName, indexedCols, indexedVals,
                    nonIndexedCols.toArray(new String[0]),
                    nonIndexedVals.toArray(new String[0]));
            // Trace: YES "Indexed columns:" (only indexed cols), YES "Non Indexed:" (all cols)
            String traceEntry = "Select index, Indexed columns: " + indexedCols.toString()
                    + ", Non Indexed: " + Arrays.toString(cols)
                    + ", Final count: " + result.size();
            t.addTrace(traceEntry);
        }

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
        int totalRecords = 0;

        for (int i = 0; i < indexedCols.size(); i++)
        {
            BitmapIndex bitmapIndex = FileManager.loadTableIndex(tableName, indexedCols.get(i));
            if (bitmapIndex == null) continue;

            String bits = bitmapIndex.getBits(indexedVals.get(i));
            totalRecords = bits.length();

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
            // No index found, return empty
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
     * Validates the table by comparing the trace with actual pages on disk.
     * Returns list of records from missing pages.
     */
    public static ArrayList<String[]> validateRecords(String tableName)
    {
        Table t = FileManager.loadTable(tableName);

        int pageCount = t.getPageCount();
        int missingRecords = 0;
        ArrayList<String[]> missingList = new ArrayList<String[]>();

        // Check each full page (not the last page if partial)
        // The test deletes pages 0..pageCount-2 randomly
        // We need to reconstruct expected records from the trace
        // Strategy: use the trace to know what was inserted at each page position.

        // Parse inserted records from trace to know which records belong to which page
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
                    missingRecords++;
                }
            }
        }

        // Update trace
        t.addValidationTrace(missingRecords);
        FileManager.storeTable(tableName, t);

        return missingList;
    }

    /**
     * Recovers missing records by restoring them to their original page positions.
     * The missing list contains records in insertion order.
     * We must figure out which page each record belongs to and restore the page.
     */
    public static void recoverRecords(String tableName, ArrayList<String[]> missing)
    {
        if (missing == null || missing.isEmpty())
        {
            Table t = FileManager.loadTable(tableName);
            t.addRecoveryTrace(0, new ArrayList<Integer>());
            FileManager.storeTable(tableName, t);
            return;
        }

        Table t = FileManager.loadTable(tableName);

        // Get all records in order from the trace
        ArrayList<String[]> allRecords = getInsertedRecordsFromTrace(t);

        // Map pageNumber -> ordered list of records to put on that page
        // For each missing record, find its global index in allRecords, then compute page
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
            ArrayList<String[]> records = entry.getValue();

            // Only restore if page is actually missing
            Page existingPage = FileManager.loadTablePage(tableName, pageNum);
            if (existingPage == null)
            {
                // Rebuild the full page: get ALL records for this page from allRecords
                // (not just the ones in 'missing', in case only partial page was missing)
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

        // Add recovery trace
        t.addRecoveryTrace(missing.size(), recoveredPages);
        FileManager.storeTable(tableName, t);
    }

    /**
     * Parse the insertion trace to reconstruct all records in insertion order.
     * Trace entries look like: "Inserted:[val1, val2, ...], at page number:N, ..."
     */
    private static ArrayList<String[]> getInsertedRecordsFromTrace(Table t)
    {
        // We need to read from the actual pages since the trace format is complex to parse.
        // Better approach: use the Table's recordsCount and pageCount to know what to expect,
        // and read actual pages that exist. But we need to know ALL records including those
        // from missing pages.
        //
        // The ONLY reliable source is the trace.
        // Trace format: "Inserted:[a0, b0, c0], at page number:0, execution time (mil):X"
        //
        // Let's parse the trace.

        ArrayList<String[]> records = new ArrayList<String[]>();

        // Access the trace via getFullTrace and parse it line by line
        String fullTrace = t.getFullTrace();
        String[] lines = fullTrace.split("\n");

        for (String line : lines)
        {
            if (line.startsWith("Inserted:"))
            {
                // Format: "Inserted:[val1, val2, ...], at page number:N, execution time (mil):X"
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
    // Main (MS1 demo, kept for compatibility)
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
        String[] r4 = {"4", "stud4", "DMET", "9", "1.2"};
        insert("student", r4);
        String[] r5 = {"5", "stud5", "BI", "4", "3.5"};
        insert("student", r5);
        System.out.println("Output of selecting the whole table content:");
        ArrayList<String[]> result1 = select("student");
        for (String[] array : result1)
        {
            for (String str : array)
            {
                System.out.print(str + " ");
            }
            System.out.println();
        }
        System.out.println("--------------------------------");
        System.out.println("Output of selecting the output by position:");
        ArrayList<String[]> result2 = select("student", 1, 1);
        for (String[] array : result2)
        {
            for (String str : array)
            {
                System.out.print(str + " ");
            }
            System.out.println();
        }
        System.out.println("--------------------------------");
        System.out.println("Output of selecting the output by column condition:");
        ArrayList<String[]> result3 = select("student", new String[]{"gpa"}, new String[]{"1.2"});
        for (String[] array : result3)
        {
            for (String str : array)
            {
                System.out.print(str + " ");
            }
            System.out.println();
        }
        System.out.println("--------------------------------");
        System.out.println("Full Trace of the table:");
        System.out.println(getFullTrace("student"));
        System.out.println("--------------------------------");
        System.out.println("Last Trace of the table:");
        System.out.println(getLastTrace("student"));
        System.out.println("--------------------------------");
        System.out.println("The trace of the Tables Folder:");
        System.out.println(FileManager.trace());
        FileManager.reset();
        System.out.println("--------------------------------");
        System.out.println("The trace of the Tables Folder after resetting:");
        System.out.println(FileManager.trace());
    }
}
