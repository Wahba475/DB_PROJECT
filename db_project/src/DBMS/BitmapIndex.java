package DBMS;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

public class BitmapIndex implements Serializable
{
    private static final long serialVersionUID = 1L;

    // Maps value -> bitstring (e.g., "CS" -> "10110")
    private HashMap<String, StringBuilder> bitmap;
    // Total number of records indexed
    private int recordCount;

    public BitmapIndex()
    {
        this.bitmap = new HashMap<String, StringBuilder>();
        this.recordCount = 0;
    }

    /**
     * Add a record's value to the index.
     * Appends '0' to all other bitmaps, and '1' to this value's bitmap.
     * If the value is new, creates a bitmap of all zeros then sets the last bit to 1.
     */
    public void addRecord(String value)
    {
        // Append '0' to all existing bitmaps
        for (Map.Entry<String, StringBuilder> entry : bitmap.entrySet())
        {
            entry.getValue().append('0');
        }

        // Now handle the actual value
        if (!bitmap.containsKey(value))
        {
            // Create a new bitmap: all zeros for existing records
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < recordCount; i++)
            {
                sb.append('0');
            }
            sb.append('1'); // the current record matches
            bitmap.put(value, sb);
        }
        else
        {
            // Set the last bit to 1 (it was set to 0 in the loop above)
            StringBuilder sb = bitmap.get(value);
            sb.setCharAt(sb.length() - 1, '1');
        }

        recordCount++;
    }

    /**
     * Get the bitstring for a given value.
     * If value does not exist, return a string of all zeros of length recordCount.
     */
    public String getBits(String value)
    {
        if (bitmap.containsKey(value))
        {
            return bitmap.get(value).toString();
        }
        // Return all zeros for non-existent values
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < recordCount; i++)
        {
            sb.append('0');
        }
        return sb.toString();
    }

    /**
     * Perform bitwise AND of two bitstrings.
     * Both strings must be of equal length.
     */
    public static String bitwiseAnd(String a, String b)
    {
        if (a.length() != b.length())
            return a; // safety fallback
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < a.length(); i++)
        {
            result.append((a.charAt(i) == '1' && b.charAt(i) == '1') ? '1' : '0');
        }
        return result.toString();
    }

    public int getRecordCount()
    {
        return recordCount;
    }

    public boolean hasValue(String value)
    {
        return bitmap.containsKey(value);
    }
}
