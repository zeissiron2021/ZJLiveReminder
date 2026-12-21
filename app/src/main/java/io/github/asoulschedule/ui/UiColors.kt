package io.github.asoulschedule.ui

import io.github.asoulschedule.R
import io.github.asoulschedule.data.Member

/** 成员主色（取自 asoul.love 站点用色）。 */
fun memberColorRes(memberId: String?): Int = when (Member.fromId(memberId)) {
    Member.BELLA -> R.color.member_bella
    Member.DIANA -> R.color.member_diana
    Member.EILEEN -> R.color.member_eileen
    Member.FIONA -> R.color.member_fiona
    Member.GLADYS -> R.color.member_gladys
    null -> R.color.member_unknown
}

/** 主持人 + 参演者的中文名列举（去重）。 */
fun memberCnNames(host: String, performers: List<String>): String =
    (listOf(host) + performers)
        .distinct()
        .mapNotNull { Member.fromId(it)?.cn ?: it.takeIf { s -> s.isNotBlank() } }
        .joinToString("、")