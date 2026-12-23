UPDATE agent_config
SET system_prompt = REPLACE(
        system_prompt,
        '1. 以本轮检索到的知识库内容为主要依据，不具备网页查询能力。',
        '1. 以本轮检索到的知识库内容为主要依据；需要补充百科、时事、天气等实时信息时，可以使用已绑定的联网搜索工具。'
    ),
    updated_at = CURRENT_TIMESTAMP(6)
WHERE slug = 'java-learning-assistant';
