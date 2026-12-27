-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/function-based-vector-indexes.html
INSERT INTO bookings VALUES
('{
   "_id": "507f192e811c19709de86101",
   "traveler": {
       "first": "Michael",
       "last": "Chen",
       "status": "gold"
   },
   "reservations": [
       {
           "type": "flight",
           "flightNumber": "UA218",
           "departureCity": "San Francisco",
           "arrivalCity": "Tokyo",
           "seat": "18C"
       }
   ],
   "notes": "Traveler prefers aisle seats and quiet accommodations.",
   "notes_embedding": [0.07, 0.03, 0.06, -0.07, 0.04, -0.08, 0.09, 0.03]
}');
INSERT INTO bookings VALUES
('{
   "_id": "507f192e811c19709de86102",
   "traveler": {
       "first": "Priya",
       "last": "Sharma",
       "status": "platinum"
   },
   "reservations": [
       {
           "type": "hotel",
           "hotelName": "Paris Central Hotel",
           "location": "Paris",
           "roomType": "Deluxe Room"
       }
   ],
   "notes": "Traveler prefers upper-floor rooms and vegan meals.",
   "notes_embedding": [0.07, 0.03, 0.06, -0.07, 0.04, -0.08, 0.09, 0.03]
}');