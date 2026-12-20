package com.example.fillup

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.commit
import androidx.fragment.app.FragmentTransaction
import androidx.lifecycle.Lifecycle
import com.example.fillup.databinding.ActivityMainBinding
import com.example.fillup.ui.calendar.CalendarFragment
import com.example.fillup.ui.archive.ArchiveFragment
import com.example.fillup.ui.search.SearchFragment
import com.example.fillup.ui.common.AppMessenger
import com.example.fillup.ui.common.GoalNavigator
import com.example.fillup.ui.detail.GoalDetailFragment
import com.example.fillup.ui.focus.FocusFragment
import com.example.fillup.ui.home.HomeFragment
import com.example.fillup.ui.stats.StatsFragment
import com.example.fillup.ui.today.TodayFragment
import com.google.android.material.snackbar.Snackbar

/**
 * 하단 탭 5개를 Fragment show/hide 로 전환한다.
 * replace 대신 show/hide 를 쓰면 탭을 오가도 스크롤 위치 등 화면 상태가 유지된다.
 * 목표 상세·보관함은 현재 화면 위에 back stack 으로 쌓고, 그동안 하단 탭은 숨긴다.
 */
class MainActivity : AppCompatActivity(), GoalNavigator, AppMessenger {

    private lateinit var binding: ActivityMainBinding

    companion object {
        /** 알림에서 열 때: 집중 탭으로 이동 */
        const val EXTRA_OPEN_FOCUS = "open_focus"
        private const val UNDO_DURATION_MS = 5_000
    }

    private enum class Tab(val itemId: Int, val tag: String) {
        HOME(R.id.nav_home, "tab_home"),
        TODAY(R.id.nav_today, "tab_today"),
        FOCUS(R.id.nav_focus, "tab_focus"),
        CALENDAR(R.id.nav_calendar, "tab_calendar"),
        STATS(R.id.nav_stats, "tab_stats"),
        ;

        companion object {
            fun of(itemId: Int) = entries.first { it.itemId == itemId }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 상태 바 영역만큼 콘텐츠를 내린다. 하단은 BottomNavigationView 가 직접 처리.
        ViewCompat.setOnApplyWindowInsetsListener(binding.fragmentContainer) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            insets
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            showTab(Tab.of(item.itemId))
            true
        }
        // 같은 탭을 다시 눌렀을 때는 아무 것도 하지 않음 (추후 맨 위로 스크롤 등에 사용)
        binding.bottomNav.setOnItemReselectedListener { }

        // 첫 실행: 홈 탭은 메뉴의 첫 항목이라 이미 선택 상태 → 프래그먼트만 붙인다.
        // 프로세스 복원 시에는 FragmentManager 가 show/hide 상태까지 복원한다.
        if (savedInstanceState == null) showTab(Tab.HOME)

        supportFragmentManager.addOnBackStackChangedListener { updateBottomNavVisibility() }
        updateBottomNavVisibility()
        openFocusIfRequested(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFocusIfRequested(intent)
    }

    /** 집중 완료 알림을 눌러 들어오면 집중 탭(완료 화면)을 연다 */
    private fun openFocusIfRequested(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_FOCUS, false) != true) return
        intent.removeExtra(EXTRA_OPEN_FOCUS) // 화면 회전 등으로 다시 처리되지 않도록
        supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        binding.bottomNav.selectedItemId = R.id.nav_focus
    }

    override fun openGoalDetail(goalId: Long, focusChapterId: Long?) {
        // 빠르게 두 번 눌러도 상세가 겹쳐 쌓이지 않도록
        if (supportFragmentManager.findFragmentByTag(GoalDetailFragment.TAG) != null) return
        pushScreen(GoalDetailFragment.newInstance(goalId, focusChapterId), GoalDetailFragment.TAG)
    }

    override fun openArchive() {
        if (supportFragmentManager.findFragmentByTag(ArchiveFragment.TAG) != null) return
        pushScreen(ArchiveFragment(), ArchiveFragment.TAG)
    }

    override fun openSearch() {
        if (supportFragmentManager.findFragmentByTag(SearchFragment.TAG) != null) return
        pushScreen(SearchFragment(), SearchFragment.TAG)
    }

    /** 지금 보이는 화면(탭 또는 보관함)을 숨기고 새 화면을 위에 쌓는다. 뒤로 가면 원래대로 돌아온다. */
    private fun pushScreen(fragment: Fragment, tag: String) {
        val fm = supportFragmentManager
        fm.commit {
            setReorderingAllowed(true)
            setCustomAnimations(R.anim.slide_in_right, R.anim.fade_out, R.anim.fade_in, R.anim.slide_out_right)
            fm.fragments.filter { it.id == R.id.fragment_container && !it.isHidden }.forEach { pause(it) }
            add(R.id.fragment_container, fragment, tag)
            addToBackStack(tag)
        }
        // commit 은 비동기라 같은 프레임의 두 번째 탭은 위 검사를 통과해 버린다 → 바로 반영
        fm.executePendingTransactions()
    }

    override fun showAppMessage(message: String, actionLabel: Int?, action: (() -> Unit)?) {
        // 화면을 닫는 중이면(popBackStack) 닫힌 뒤 하단 탭이 다시 보일 때 띄운다
        binding.root.post {
            val snackbar = Snackbar.make(binding.root, message, if (action != null) UNDO_DURATION_MS else Snackbar.LENGTH_SHORT)
            if (binding.bottomNav.isVisible) snackbar.setAnchorView(binding.bottomNav)
            if (actionLabel != null && action != null) snackbar.setAction(actionLabel) { action() }
            snackbar.show()
        }
    }

    /** 상세 화면이 떠 있는 동안에는 하단 탭을 숨긴다 */
    private fun updateBottomNavVisibility() {
        val showNav = supportFragmentManager.backStackEntryCount == 0
        binding.bottomNav.isVisible = showNav
        binding.bottomNavDivider.isVisible = showNav
    }

    private fun showTab(tab: Tab) {
        val fm = supportFragmentManager
        fm.commit {
            setReorderingAllowed(true)
            Tab.entries.forEach { other ->
                if (other != tab) fm.findFragmentByTag(other.tag)?.let { pause(it) }
            }
            val existing = fm.findFragmentByTag(tab.tag)
            if (existing == null) {
                add(R.id.fragment_container, createFragment(tab), tab.tag)
            } else {
                show(existing)
                setMaxLifecycle(existing, Lifecycle.State.RESUMED)
            }
        }
    }

    private fun createFragment(tab: Tab): Fragment = when (tab) {
        Tab.HOME -> HomeFragment()
        Tab.TODAY -> TodayFragment()
        Tab.FOCUS -> FocusFragment()
        Tab.CALENDAR -> CalendarFragment()
        Tab.STATS -> StatsFragment()
    }
}

/**
 * 화면을 숨기면서 STARTED 까지만 두고 RESUMED 는 빼앗는다.
 * 탭 화면들은 RESUMED 일 때만 데이터를 받으므로, 숨겨진 탭이 뒤에서 계산·그리기를 계속하지 않는다.
 * (CREATED 로 내리면 뷰가 파괴돼 스크롤 위치가 사라지므로 STARTED 로 둔다.)
 * back stack 으로 되돌리면 setMaxLifecycle 도 함께 되돌아간다.
 */
private fun FragmentTransaction.pause(fragment: Fragment) {
    hide(fragment)
    setMaxLifecycle(fragment, Lifecycle.State.STARTED)
}
