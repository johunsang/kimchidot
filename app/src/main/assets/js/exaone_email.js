// LG 가입·로그인의 비어 있는 이메일 칸을 한 번만 채운다. 제출은 사용자가 한다.
(function(email) {
    if (location.origin !== 'https://id.exaone.ai' || !/^\/(login|signup)\/?$/.test(location.pathname)) return false;
    var field = document.querySelector('input[type=email]');
    if (!field || field.disabled || field.readOnly || field.value || field.dataset.kimchiEmailOffered) return false;
    field.dataset.kimchiEmailOffered = '1';
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(field, email);
    field.dispatchEvent(new Event('input', {bubbles:true}));
    field.dispatchEvent(new Event('change', {bubbles:true}));
    return true;
})
