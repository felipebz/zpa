-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/json-search-index-ad-hoc-queries-and-full-text-search.html
BEGIN
  CTX_DDL.create_path_list(
    'bookings_path_list',
    CTX_DDL.PATHLIST_JSON,
    CTX_DDL.PATHLIST_INCLUDE);

  CTX_DDL.add_path('bookings_path_list', 'TEXT', '$.notes');
  CTX_DDL.add_path(
    'bookings_path_list',
    'NUMBER',
    '$.traveler.loyaltyPoints');
  CTX_DDL.add_path(
    'bookings_path_list',
    'VARCHAR2',
    '$.traveler.email');
  CTX_DDL.add_path(
    'bookings_path_list',
    'VARCHAR2',
    '$.traveler.status');
END;
/
CREATE SEARCH INDEX bookings_path_idx ON bookings (data)
  FOR JSON PARAMETERS ('PATHLIST bookings_path_list');