package com.example.fillup

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import com.example.fillup.databinding.ActivityMainBinding
import com.example.fillup.ui.common.PlaceholderFragment
import com.example.fillup.ui.home.HomeFragment

/**
 * 하단 탭 5개를 Fragment show/hide 로 전환한다.
 * replace 대신 show/hide 를 쓰면 탭을 오가도 스크롤 위치 등 화면 상태가 유지된다.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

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
    }

    private fun showTab(tab: Tab) {
        val fm = supportFragmentManager
        fm.commit {
            setReorderingAllowed(true)
            Tab.entries.forEach { other ->
                if (other != tab) fm.findFragmentByTag(other.tag)?.let { hide(it) }
            }
            val existing = fm.findFragmentByTag(tab.tag)
            if (existing == null) {
                add(R.id.fragment_container, createFragment(tab), tab.tag)
            } else {
                show(existing)
            }
        }
    }

    private fun createFragment(tab: Tab): Fragment = when (tab) {
        Tab.HOME -> HomeFragment()
        Tab.TODAY -> PlaceholderFragment.newInstance(R.string.tab_today, R.drawable.ic_today)
        Tab.FOCUS -> PlaceholderFragment.newInstance(R.string.tab_focus, R.drawable.ic_timer)
        Tab.CALENDAR -> PlaceholderFragment.newInstance(R.string.tab_calendar, R.drawable.ic_calendar)
        Tab.STATS -> PlaceholderFragment.newInstance(R.string.tab_stats, R.drawable.ic_stats)
    }
}
