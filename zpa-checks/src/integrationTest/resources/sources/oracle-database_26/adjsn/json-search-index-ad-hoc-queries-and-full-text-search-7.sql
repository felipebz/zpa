-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/json-search-index-ad-hoc-queries-and-full-text-search.html
CREATE SEARCH INDEX bookings_text_idx ON bookings (data)
  FOR JSON PARAMETERS ('SEARCH_ON
    TEXT INCLUDE ($.notes,
                  $.traveler.email)');