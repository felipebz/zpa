-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/json-search-index-ad-hoc-queries-and-full-text-search.html
CREATE SEARCH INDEX bookings_text_value_idx ON bookings (data)
  FOR JSON PARAMETERS ('SEARCH_ON
    TEXT INCLUDE ($.notes)
    VALUE(NUMBER) INCLUDE ($.traveler.loyaltyPoints)
    VALUE(VARCHAR2) INCLUDE ($.traveler.email,
                             $.traveler.status)');