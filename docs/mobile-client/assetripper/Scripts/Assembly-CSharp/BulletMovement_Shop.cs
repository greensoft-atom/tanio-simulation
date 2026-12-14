using UnityEngine;

public class BulletMovement_Shop : MonoBehaviour
{
	public float endSpeed;

	public float bulletTime;

	private float startTime;

	private float speed;

	private float startSpeed;

	private float timePassed;

	private Transform thisTr;

	private void Awake()
	{
		thisTr = GetComponent<Transform>();
	}

	private void OnEnable()
	{
		startTime = Time.time;
		speed = endSpeed + 10f;
		startSpeed = speed;
		timePassed = 0f;
	}

	private void Update()
	{
		timePassed += Time.deltaTime;
		speed = Mathf.Lerp(startSpeed, endSpeed, timePassed / (bulletTime / 6f));
		if (Time.time - startTime <= bulletTime)
		{
			thisTr.Translate(Vector3.forward * speed * Time.deltaTime);
		}
		else
		{
			DisableBullet();
		}
	}

	private void DisableBullet()
	{
		base.gameObject.SetActive(value: false);
	}
}
