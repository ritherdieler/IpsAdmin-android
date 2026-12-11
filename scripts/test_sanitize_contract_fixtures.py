#!/usr/bin/env python3
"""Run with: python3 scripts/test_sanitize_contract_fixtures.py"""
import unittest

from sanitize_contract_fixtures import clean


class SanitizeTest(unittest.TestCase):
    def test_upper_case_personal_values_are_replaced(self):
        out = clean({"customerFirstName": "MARIA", "customerLastName": "QUISPE", "username": "JPEREZ", "serialNumber": "HWTC15F5E946"})
        for value in out.values():
            self.assertTrue(value.startswith("texto "), value)

    def test_enums_are_kept_only_under_known_keys(self):
        out = clean({"status": "EN_CURSO", "type": "TECHNICIAN", "origin": "APP", "preferredSlot": "AFTERNOON", "priority": "Alta", "category": "Internet Lento"})
        self.assertEqual(
            {"status": "EN_CURSO", "type": "TECHNICIAN", "origin": "APP", "preferredSlot": "AFTERNOON", "priority": "Alta", "category": "Internet Lento"},
            out,
        )

    def test_numeric_identity_documents_and_phones_are_replaced(self):
        out = clean({"phone": 987654321, "dni": 45678912, "customerPhone": 912345678, "ruc": 20123456789, "id": 42, "amount": 50.5})
        self.assertEqual({"phone": 900000000, "dni": 90000000, "customerPhone": 900000000, "ruc": 90000000000, "id": 42, "amount": 50.5}, out)

    def test_camel_case_coordinates_are_replaced(self):
        out = clean({"customerLatitude": -11.495123, "napLongitude": -77.20811, "lat": "-11.49", "lng": -77.2, "latitude": None})
        self.assertEqual({"customerLatitude": -11.1, "napLongitude": -77.6, "lat": "-11.1", "lng": -77.6, "latitude": None}, out)

    def test_tokens_urls_emails_ips_and_digit_strings(self):
        out = clean({"accessToken": "eyJabc", "obsSessionToken": "s3cr3t", "password": "hash", "sheetImageUrl": "https://files/x.jpg",
                     "email": "ana@gmail.com", "ip": "192.168.100.7", "dni": "45678912"})
        self.assertEqual(
            {"accessToken": "test-accessToken", "obsSessionToken": "test-obsSessionToken", "password": "test-password",
             "sheetImageUrl": "https://example.com/sheetimageurl", "email": "user@example.com", "ip": "10.0.0.1", "dni": "90000000"},
            out,
        )

    def test_dates_nulls_booleans_and_shape_are_kept(self):
        data = {"createdAt": "2026-10-19T09:35:03.851-05:00", "preferredDate": "2026-11-10", "closedAt": None, "verified": True, "items": []}
        self.assertEqual(data, clean(data))

    def test_lists_keep_a_few_items_that_cover_every_field(self):
        items = [{"a": 1, "b": None}] * 10 + [{"a": 2, "b": 5}]
        out = clean(items)
        self.assertLessEqual(len(out), 4)
        self.assertTrue(any(item["b"] is not None for item in out))


if __name__ == "__main__":
    unittest.main()
