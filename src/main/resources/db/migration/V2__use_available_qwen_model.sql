UPDATE agent_config
SET model_name = 'qwen3.7-plus',
    updated_at = CURRENT_TIMESTAMP(6)
WHERE model_name = 'qwen-plus';
