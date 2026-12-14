using System;
using UnityEngine.Playables;

namespace UnityEngine.Timeline;

public class ParticleControlPlayable : PlayableBehaviour
{
	private const float kUnsetTime = -1f;

	private float m_LastTime = -1f;

	private float m_LastPsTime = -1f;

	private uint m_RandomSeed = 1u;

	private ParticleSystem m_ParticleSystem;

	public ParticleSystem particleSystem => m_ParticleSystem;

	public static ScriptPlayable<ParticleControlPlayable> Create(PlayableGraph graph, ParticleSystem component, uint randomSeed)
	{
		if (component == null)
		{
			return ScriptPlayable<ParticleControlPlayable>.Null;
		}
		ScriptPlayable<ParticleControlPlayable> result = ScriptPlayable<ParticleControlPlayable>.Create(graph);
		result.GetBehaviour().Initialize(component, randomSeed);
		return result;
	}

	public void Initialize(ParticleSystem particleSystem, uint randomSeed)
	{
		m_RandomSeed = Math.Max(1u, randomSeed);
		m_ParticleSystem = particleSystem;
	}

	public override void PrepareFrame(Playable playable, FrameData data)
	{
		if (particleSystem == null || !particleSystem.gameObject.activeInHierarchy)
		{
			return;
		}
		if (particleSystem.randomSeed != m_RandomSeed)
		{
			particleSystem.Stop();
			particleSystem.useAutoRandomSeed = false;
			particleSystem.randomSeed = m_RandomSeed;
		}
		float num = (float)playable.GetTime();
		if (!Mathf.Approximately(m_LastTime, -1f) && Mathf.Approximately(m_LastTime, num))
		{
			return;
		}
		float num2 = Time.fixedDeltaTime * 0.5f;
		float num3 = num;
		float num4 = num3 - m_LastTime;
		if (num3 < m_LastTime || num3 < num2 || Mathf.Approximately(m_LastTime, -1f) || num4 > particleSystem.main.duration || !Mathf.Approximately(m_LastPsTime, particleSystem.time))
		{
			particleSystem.Simulate(0f, withChildren: true, restart: true);
			particleSystem.Simulate(num3, withChildren: true, restart: false);
		}
		else
		{
			float num5 = num3 % particleSystem.main.duration;
			float num6 = num5 - particleSystem.time;
			if (num6 < 0f - num2)
			{
				num6 = num5 + particleSystem.main.duration - particleSystem.time;
			}
			particleSystem.Simulate(num6, withChildren: true, restart: false);
		}
		m_LastPsTime = particleSystem.time;
		m_LastTime = num;
	}

	public override void OnBehaviourPlay(Playable playable, FrameData info)
	{
		m_LastTime = -1f;
	}

	public override void OnBehaviourPause(Playable playable, FrameData info)
	{
		m_LastTime = -1f;
	}
}
