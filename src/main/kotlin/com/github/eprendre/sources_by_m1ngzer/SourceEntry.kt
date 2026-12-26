package com.github.eprendre.sources_by_m1ngzer

import com.github.eprendre.sources_by_audnext.SourceEntry as AudnextEntry
import com.github.eprendre.sources_by_bili.SourceEntry as BiliEntry
import com.github.eprendre.tingshu.sources.TingShu

object SourceEntry {

    /**
     * 源包显示名
     */
    @JvmStatic
    fun getDesc(): String {
        return "自用（GitHub）"
    }

    /**
     * 内容分类标识，同名的会聚合在一起展示
     */
    @JvmStatic
    fun getCategory(): String {
        return "自用（GitHub）"
    }

    /**
     * 返回此包下面的源，以后新增站点就在这里加一个类
     */
    @JvmStatic
    fun getSources(): List<TingShu> {
        return listOf(ShuYinFm, TingYouFm) + BiliEntry.getSources() + AudnextEntry.getSources()
    }
}
