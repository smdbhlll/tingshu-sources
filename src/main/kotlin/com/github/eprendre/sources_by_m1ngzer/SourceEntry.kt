package com.github.eprendre.sources_by_m1ngzer

import com.github.eprendre.tingshu.sources.TingShu

object SourceEntry {

    /**
     * 说明
     */
    @JvmStatic
    fun getDesc(): String {
        return "smdbhlll 听书源：哔哩哔哩、听友听书、书音FM"
    }

    /**
     * 内容分类标识，同名的会聚合在一起展示
     */
    @JvmStatic
    fun getCategory(): String {
        return "听书"
    }

    /**
     * 返回此包下面的源，以后新增站点就在这里加一个类
     */
    @JvmStatic
    fun getSources(): List<TingShu> {
        return listOf(
            ShuYinFm,
            TingYouFm,
        ) + com.github.eprendre.sources_by_bili.SourceEntry.getSources()
    }
}
