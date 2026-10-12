package com.vilync.ophthalmicerp.feature.payment.domain

import androidx.compose.ui.graphics.Color

data class ExpenseCategory(
    val id: String,
    val name: String,
    val subheads: List<String>,
    val color: Color,
    val description: String
)

object ExpenseCategoryRegistry {
    val Categories = listOf(
        ExpenseCategory(
            "STAFF",
            "Employee & Staff",
            listOf("Salary & Wages", "Staff Incentives", "Staff Welfare"),
            Color(0xFFE3F2FD), // Very light blue
            "Salary, Staff etc."
        ),
        ExpenseCategory(
            "ADMIN",
            "Office & Administration",
            listOf("Office Rent", "Electricity", "Phone & Internet", "Office Expenses", "Repair & Maintenance"),
            Color(0xFFF3E5F5), // Very light lavender
            "Rent, Electricity etc."
        ),
        ExpenseCategory(
            "MARKETING",
            "Sales & Marketing",
            listOf("Marketing", "Sales Promotion", "Customer/Doctor Meeting", "Exhibition & Conference"),
            Color(0xFFE8F5E9), // Very light green
            "Marketing, Promotion"
        ),
        ExpenseCategory(
            "TRAVEL",
            "Travel & Vehicle",
            listOf("Travel & Conveyance", "Fuel & Vehicle", "Parking & Toll"),
            Color(0xFFFFFDE7), // Very light yellow
            "Travel, Fuel etc."
        ),
        ExpenseCategory(
            "LOGISTICS",
            "Logistics & Delivery",
            listOf("Courier & Freight", "Packing & Delivery"),
            Color(0xFFFFF3E0), // Very light orange
            "Courier, Packing etc."
        ),
        ExpenseCategory(
            "COMPLIANCE",
            "Professional & Compliance",
            listOf("Professional Fees", "Accounting/CA Fees", "Legal Fees", "Taxes & Govt. Fees", "Insurance"),
            Color(0xFFF3E5F5), // Very light purple (used lavender before, using slightly different purple)
            "Professional & Compliance"
        ),
        ExpenseCategory(
            "FINANCE",
            "Finance & Other",
            listOf("Bank Charges", "Interest & Finance", "Miscellaneous"),
            Color(0xFFFCE4EC), // Very light pink
            "Bank, Interest etc."
        )
    )
}
