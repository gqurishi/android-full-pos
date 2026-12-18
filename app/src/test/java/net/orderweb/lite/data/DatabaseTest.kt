package net.orderweb.lite.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.menu.Allergen
import net.orderweb.lite.data.menu.Category
import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.MenuOption
import net.orderweb.lite.data.menu.MenuRepository
import net.orderweb.lite.data.menu.OptionGroup
import net.orderweb.lite.data.staff.RoomStaffRepository
import net.orderweb.lite.data.staff.SaveStaffResult
import net.orderweb.lite.data.staff.StaffEdit
import net.orderweb.lite.data.staff.StaffRole
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseTest {
    private lateinit var db: AppDatabase
    private lateinit var menu: MenuRepository
    private lateinit var staff: RoomStaffRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        menu = MenuRepository(db)
        staff = RoomStaffRepository(db)
    }

    @After fun tearDown() = db.close()

    @Test fun `seed adds sample menu once`() = runTest {
        menu.seedIfEmpty(); menu.seedIfEmpty()
        val categories = menu.categories.first()
        assertEquals(listOf("Coffee", "Tea", "Cold drinks", "Cakes & bakes", "Sandwiches"), categories.map { it.name })
        val latte = menu.items.first().first { it.name == "Latte" }
        assertEquals(340L, latte.pricePence)
        assertEquals(listOf("Size", "Milk", "Extras"), latte.optionGroups.map { it.name })
        assertEquals(30L, latte.optionGroups[1].options.first { it.name == "Oat" }.priceDeltaPence)
    }

    @Test fun `save item replaces options and delete category removes items`() = runTest {
        val catId = menu.saveCategory(Category(name = "Coffee"))
        val id = menu.saveItem(
            MenuItem(categoryId = catId, name = "Latte", pricePence = 300, allergens = setOf(Allergen.Milk),
                optionGroups = listOf(OptionGroup(name = "Milk", options = listOf(MenuOption(name = "Oat", priceDeltaPence = 30))))),
        )
        val saved = menu.items.first().single()
        menu.saveItem(saved.copy(pricePence = 320, optionGroups = listOf(OptionGroup(name = "Size", options = listOf(MenuOption(name = "Large", priceDeltaPence = 50))))))
        val updated = menu.items.first().single()
        assertEquals(id, updated.id)
        assertEquals(320L, updated.pricePence)
        assertEquals(setOf(Allergen.Milk), updated.allergens)
        assertEquals(listOf("Size"), updated.optionGroups.map { it.name })
        assertEquals(1, menu.categories.first().single().itemCount)

        menu.deleteCategory(catId)
        assertTrue(menu.items.first().isEmpty())
    }

    @Test fun `categories can be reordered`() = runTest {
        val a = menu.saveCategory(Category(name = "A"))
        menu.saveCategory(Category(name = "B"))
        menu.moveCategory(a, +1)
        assertEquals(listOf("B", "A"), menu.categories.first().map { it.name })
    }

    @Test fun `staff pins log in and must be unique`() = runTest {
        staff.seedIfEmpty(); staff.seedIfEmpty()
        assertEquals(1, staff.staff.first().size) // a new install has one default admin
        assertEquals(StaffRole.Admin, staff.findByPin("1111")?.role)
        assertNull(staff.findByPin("0000"))

        val dup = staff.save(StaffEdit(name = "New Person", role = StaffRole.Basic, pin = "1111"))
        assertTrue(dup is SaveStaffResult.Invalid && dup.pinError != null)

        assertEquals(SaveStaffResult.Saved, staff.save(StaffEdit(name = "New Person", role = StaffRole.Basic, pin = "4321")))
        assertEquals(StaffRole.Basic, staff.findByPin("4321")?.role)
    }

    @Test fun `last admin cannot be removed or demoted`() = runTest {
        staff.seedIfEmpty()
        val sarah = staff.staff.first().first { it.staff.role == StaffRole.Admin }.staff
        assertTrue(staff.delete(sarah.id) is SaveStaffResult.Invalid)
        val demote = staff.save(StaffEdit(id = sarah.id, name = sarah.name, role = StaffRole.Basic, pin = ""))
        assertTrue(demote is SaveStaffResult.Invalid)
        // Blank PIN keeps the old one.
        assertEquals(SaveStaffResult.Saved, staff.save(StaffEdit(id = sarah.id, name = "Sarah M", role = StaffRole.Admin, pin = "")))
        assertEquals("Sarah M", staff.findByPin("1111")?.name)
    }

    @Test fun `inactive staff cannot log in, clock toggles`() = runTest {
        staff.seedIfEmpty()
        staff.save(StaffEdit(name = "Tom Hughes", role = StaffRole.Basic, pin = "2222"))
        val tom = staff.findByPin("2222")!!
        assertTrue(staff.toggleClock(tom.id, 1_000))
        assertFalse(staff.toggleClock(tom.id, 2_000))
        assertTrue(staff.toggleClock(tom.id, 3_000))
        assertTrue(staff.staff.first().first { it.staff.id == tom.id }.clockedIn)

        staff.save(StaffEdit(id = tom.id, name = tom.name, role = StaffRole.Basic, pin = "", active = false))
        assertNull(staff.findByPin("1111"))
    }
}
