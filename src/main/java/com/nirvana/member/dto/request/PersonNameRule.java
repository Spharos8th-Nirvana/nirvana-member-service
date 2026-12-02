package com.nirvana.member.dto.request;

import java.util.regex.Pattern;

/**
 * 국가별 이름 규칙(AUTH-96). Auth 가입 검증(SignupRequest)과 같은 규칙이다. 공통 모듈이 생기면 그쪽으로 옮긴다.
 * <ul>
 *   <li>대한민국: 한글 음절만 허용한다.</li>
 *   <li>그 외 국가: 문자·결합 부호, 이름 내부 공백, 기호(- ' ’ .)를 허용하고 한글은 금지한다.</li>
 *   <li>국가 미선택: 그 외 국가 규칙에서 한글 금지만 뺀다.</li>
 * </ul>
 * 숫자와 이모지는 문자(\p{L})가 아니므로 모든 경우에 거부된다.
 */
final class PersonNameRule {
    private static final Pattern KOREAN_NAME = Pattern.compile("[가-힣]+");
    private static final Pattern INTERNATIONAL_NAME =
            Pattern.compile("[\\p{L}\\p{M}'’.-]+(?: +[\\p{L}\\p{M}'’.-]+)*");
    private static final Pattern HANGUL = Pattern.compile("\\p{IsHangul}");

    private PersonNameRule() {
    }

    static boolean isValid(String name, String countryCode) {
        if ("KR".equalsIgnoreCase(countryCode)) {
            return KOREAN_NAME.matcher(name).matches();
        }
        return INTERNATIONAL_NAME.matcher(name).matches() && name.codePoints().anyMatch(Character::isLetter)
                && (countryCode == null || !HANGUL.matcher(name).find());
    }
}
